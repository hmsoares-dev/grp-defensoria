package br.gov.sp.defensoria.grp.obras.aplicacao;

import br.gov.sp.defensoria.grp.comum.EdicaoSimultanea;
import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegrasDoSistema;
import br.gov.sp.defensoria.grp.obras.dominio.DominiosAudesp;
import br.gov.sp.defensoria.grp.obras.dominio.Medicao;
import br.gov.sp.defensoria.grp.obras.dominio.Recebimento;
import br.gov.sp.defensoria.grp.obras.dominio.Recebimento.Tipo;
import br.gov.sp.defensoria.grp.obras.dominio.SituacaoObra;
import br.gov.sp.defensoria.grp.obras.infra.RecebimentoRepository;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Recebimento provisório e definitivo da obra (Lei 14.133/2021, art. 140). Os prazos são os do contrato; o GRP só
 * avisa: provisório no prazo usual depois da comunicação do término e definitivo no prazo informado no provisório.
 * Os prazos usuais e a garantia mínima ficam em Tabelas, Regras do sistema.
 */
@Service
@Transactional
public class RecebimentoService {

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final int SITUACAO_CUMPRIMENTO_INTEGRAL = 90;

    public record Dados(LocalDate dataComunicacao, LocalDate dataRecebimento, String responsaveis, String observacao,
                        Integer prazoDefinitivoDias, Integer garantiaAnos, boolean registrarEncerramento) {
    }

    public record Situacao(Recebimento provisorio, Recebimento definitivo, List<String> avisos) {
    }

    private final ObrasService obras;
    private final RecebimentoRepository recebimentos;
    private final MedicaoService medicoes;
    private final RegrasDoSistema regras;

    RecebimentoService(ObrasService obras, RecebimentoRepository recebimentos, MedicaoService medicoes,
                       RegrasDoSistema regras) {
        this.regras = regras;
        this.obras = obras;
        this.recebimentos = recebimentos;
        this.medicoes = medicoes;
    }

    @Transactional(readOnly = true)
    public Situacao situacao(Long obraId) {
        obras.obra(obraId);
        Recebimento p = recebimentos.findByObraIdAndTipo(obraId, Tipo.PROVISORIO).orElse(null);
        Recebimento d = recebimentos.findByObraIdAndTipo(obraId, Tipo.DEFINITIVO).orElse(null);
        return new Situacao(p, d, avisos(obraId, p, d, LocalDate.now()));
    }

    List<String> avisos(Long obraId, Recebimento p, Recebimento d, LocalDate hoje) {
        List<String> avisos = new ArrayList<>();
        if (p != null && p.getDataComunicacao() != null) {
            long dias = ChronoUnit.DAYS.between(p.getDataComunicacao(), p.getDataRecebimento());
            int usual = regras.inteiro(RegraSistema.OBRA_RECEBIMENTO_PROVISORIO, p.getDataComunicacao());
            if (dias > usual) {
                avisos.add("O recebimento provisório foi feito " + dias + " dias depois da comunicação do término "
                        + "(prazo usual: " + usual + " dias; vale o que o contrato disser).");
            }
        }
        if (p != null && d == null && hoje.isAfter(p.prazoDefinitivo())) {
            avisos.add("O prazo para o recebimento definitivo venceu em " + DATA.format(p.prazoDefinitivo()) + ".");
        }
        if (p != null && d != null && d.getDataRecebimento().isAfter(p.prazoDefinitivo())) {
            avisos.add("O recebimento definitivo foi feito depois do prazo (" + DATA.format(p.prazoDefinitivo()) + ").");
        }
        long rascunhos = medicoes.medicoes(obraId).stream().filter(m -> !m.aprovada()).count();
        if (rascunhos > 0 && p != null) {
            avisos.add("Há " + rascunhos + " medição(ões) em rascunho: aprove ou exclua antes de encerrar a obra.");
        }
        if (d != null) {
            Optional<SituacaoObra> atual = obras.historico(obraId).stream().findFirst();
            if (atual.isEmpty() || !DominiosAudesp.encerrada(atual.get().getCodigo())) {
                avisos.add("Registre a situação de encerramento na aba Situação: ela vai ao TCE-SP na atualização "
                        + "semestral.");
            }
        }
        return avisos;
    }

    public Recebimento salvar(Long obraId, Tipo tipo, Dados d) {
        obras.obra(obraId);
        Optional<Recebimento> provisorio = recebimentos.findByObraIdAndTipo(obraId, Tipo.PROVISORIO);
        if (tipo == Tipo.DEFINITIVO) {
            Recebimento p = provisorio.orElseThrow(
                    () -> new RegraNegocioException("Registre antes o recebimento provisório."));
            if (d.dataRecebimento() != null && d.dataRecebimento().isBefore(p.getDataRecebimento())) {
                throw new RegraNegocioException("O recebimento definitivo não pode ser antes do provisório ("
                        + DATA.format(p.getDataRecebimento()) + ").");
            }
        } else {
            recebimentos.findByObraIdAndTipo(obraId, Tipo.DEFINITIVO).ifPresent(def -> {
                if (d.dataRecebimento() != null && d.dataRecebimento().isAfter(def.getDataRecebimento())) {
                    throw new RegraNegocioException("O recebimento provisório não pode ser depois do definitivo ("
                            + DATA.format(def.getDataRecebimento()) + ").");
                }
            });
        }
        Optional<Recebimento> atual = recebimentos.findByObraIdAndTipo(obraId, tipo);
        EdicaoSimultanea.conferirExistencia(atual.orElse(null));
        Recebimento r = atual.orElseGet(() -> new Recebimento(obraId, tipo));
        LocalDate data = d.dataRecebimento() == null ? LocalDate.now() : d.dataRecebimento();
        r.alterar(d.dataComunicacao(), d.dataRecebimento(), d.responsaveis(), d.observacao(), d.prazoDefinitivoDias(),
                d.garantiaAnos(), new Recebimento.Limites(
                        regras.inteiro(RegraSistema.OBRA_RECEBIMENTO_DEFINITIVO, data),
                        regras.inteiro(RegraSistema.OBRA_GARANTIA_MINIMA, data)));
        r = recebimentos.save(r);
        if (tipo == Tipo.DEFINITIVO && d.registrarEncerramento()) {
            boolean encerrada = obras.historico(obraId).stream().findFirst()
                    .map(s -> DominiosAudesp.encerrada(s.getCodigo())).orElse(false);
            if (!encerrada) {
                obras.incluirSituacao(obraId, SITUACAO_CUMPRIMENTO_INTEGRAL, d.dataRecebimento(), null, null);
            }
        }
        return r;
    }

    public void excluir(Long obraId, Tipo tipo) {
        Recebimento r = recebimentos.findByObraIdAndTipo(obraId, tipo)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Recebimento não encontrado."));
        if (tipo == Tipo.PROVISORIO && recebimentos.findByObraIdAndTipo(obraId, Tipo.DEFINITIVO).isPresent()) {
            throw new RegraNegocioException("Exclua antes o recebimento definitivo.");
        }
        recebimentos.delete(r);
    }

    @Transactional(readOnly = true)
    public List<Recebimento> deObras(List<Long> obraIds) {
        return obraIds.isEmpty() ? List.of() : recebimentos.findByObraIdIn(obraIds);
    }

    /** Termo de recebimento em Word, para conferir, assinar e juntar ao processo. */
    @Transactional(readOnly = true)
    public byte[] termo(Long obraId, Tipo tipo) {
        Recebimento r = recebimentos.findByObraIdAndTipo(obraId, tipo)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Recebimento não encontrado."));
        var o = obras.obra(obraId);
        var c = obras.contrato(o);
        List<Medicao> lista = medicoes.medicoes(obraId);
        var resumo = medicoes.listar(obraId);
        return TermoRecebimentoDocx.gerar(r, o, c, resumo.isEmpty() ? null : resumo.getLast(), lista.size());
    }
}
