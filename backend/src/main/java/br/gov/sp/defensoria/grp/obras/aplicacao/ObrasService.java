package br.gov.sp.defensoria.grp.obras.aplicacao;

import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.regras.ListaSistema;
import br.gov.sp.defensoria.grp.comum.regras.ListasDoSistema;
import br.gov.sp.defensoria.grp.contratos.ContratosParaObras;
import br.gov.sp.defensoria.grp.contratos.ContratosParaObras.Contrato;
import br.gov.sp.defensoria.grp.obras.dominio.DominiosAudesp;
import br.gov.sp.defensoria.grp.obras.dominio.Obra;
import br.gov.sp.defensoria.grp.obras.dominio.SituacaoObra;
import br.gov.sp.defensoria.grp.obras.infra.EnvioAudespRepository;
import br.gov.sp.defensoria.grp.obras.infra.ObraRepository;
import br.gov.sp.defensoria.grp.obras.infra.SituacaoObraRepository;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Cadastro das obras e do histórico de situações. */
@Service
@Transactional
public class ObrasService {

    /** Grupos de situação para a pesquisa e os painéis. */
    public enum GrupoSituacao {
        SEM_SITUACAO, EM_EXECUCAO, ATRASADA, PARALISADA, ENCERRADA;

        public static GrupoSituacao de(SituacaoObra s) {
            if (s == null) {
                return SEM_SITUACAO;
            }
            int c = s.getCodigo();
            return DominiosAudesp.encerrada(c) ? ENCERRADA : DominiosAudesp.paralisada(c) ? PARALISADA
                    : DominiosAudesp.atrasada(c) ? ATRASADA : EM_EXECUCAO;
        }
    }

    /** Obra com o contrato e a situação mais recente, para listas. */
    public record ObraComContrato(Obra obra, Contrato contrato, SituacaoObra situacaoAtual) {
    }

    private final ObraRepository obras;
    private final SituacaoObraRepository situacoes;
    private final EnvioAudespRepository envios;
    private final ContratosParaObras contratos;
    private final ListasDoSistema listas;

    ObrasService(ObraRepository obras, SituacaoObraRepository situacoes, EnvioAudespRepository envios,
                 ContratosParaObras contratos, ListasDoSistema listas) {
        this.listas = listas;
        this.obras = obras;
        this.situacoes = situacoes;
        this.envios = envios;
        this.contratos = contratos;
    }

    @Transactional(readOnly = true)
    public Obra obra(Long id) {
        return obras.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Obra não encontrada."));
    }

    @Transactional(readOnly = true)
    public Contrato contrato(Obra obra) {
        return contratos.contrato(obra.getContratoId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Contrato da obra não encontrado."));
    }

    @Transactional(readOnly = true)
    public List<ObraComContrato> pesquisar(String texto, GrupoSituacao grupo, Long unidadeGestoraId) {
        List<Obra> todas = obras.findAll();
        if (todas.isEmpty()) {
            return List.of();
        }
        Map<Long, Contrato> porContrato = contratos.contratos(todas.stream().map(Obra::getContratoId).toList())
                .stream().collect(Collectors.toMap(Contrato::id, Function.identity()));
        Map<Long, SituacaoObra> atual = situacoesAtuais(todas.stream().map(Obra::getId).toList());
        String t = texto == null ? "" : texto.trim().toLowerCase(Locale.ROOT);
        return todas.stream()
                .map(o -> new ObraComContrato(o, porContrato.get(o.getContratoId()), atual.get(o.getId())))
                .filter(x -> x.contrato() != null)
                .filter(x -> unidadeGestoraId == null || unidadeGestoraId.equals(x.contrato().unidadeGestoraId()))
                .filter(x -> grupo == null || grupo == GrupoSituacao.de(x.situacaoAtual()))
                .filter(x -> t.isEmpty() || contem(x, t))
                .sorted(Comparator.comparing((ObraComContrato x) -> x.contrato().ano()).reversed()
                        .thenComparing(x -> x.obra().getNome()))
                .toList();
    }

    private static boolean contem(ObraComContrato x, String t) {
        Contrato c = x.contrato();
        return x.obra().getNome().toLowerCase(Locale.ROOT).contains(t)
                || c.numeroAno().contains(t)
                || c.processo().toLowerCase(Locale.ROOT).contains(t)
                || c.objeto().toLowerCase(Locale.ROOT).contains(t)
                || c.fornecedores().stream().anyMatch(f -> f.nome().toLowerCase(Locale.ROOT).contains(t));
    }

    /** Situação mais recente de cada obra (sem entrada para obra sem situação). */
    @Transactional(readOnly = true)
    public Map<Long, SituacaoObra> situacoesAtuais(List<Long> obraIds) {
        Map<Long, SituacaoObra> mapa = new HashMap<>();
        if (!obraIds.isEmpty()) {
            for (SituacaoObra s : situacoes.historicos(obraIds)) {
                mapa.putIfAbsent(s.getObra().getId(), s);
            }
        }
        return mapa;
    }

    /** Contratos que ainda não têm obra, para escolher no cadastro. */
    @Transactional(readOnly = true)
    public List<Contrato> contratosDisponiveis(String texto) {
        return contratos.pesquisar(texto).stream().filter(c -> !obras.existsByContratoId(c.id())).toList();
    }

    public Obra incluir(Long contratoId, Obra.Dados dados) {
        if (contratoId == null) {
            throw new RegraNegocioException("Escolha o contrato da obra.");
        }
        contratos.contrato(contratoId).orElseThrow(() -> new RegraNegocioException("Contrato não encontrado."));
        if (obras.existsByContratoId(contratoId)) {
            throw new RegraNegocioException("Este contrato já tem uma obra cadastrada.");
        }
        conferirListas(dados, null);
        return obras.save(new Obra(contratoId, dados));
    }

    public Obra alterar(Long id, Obra.Dados dados) {
        Obra o = obra(id);
        conferirListas(dados, o);
        o.alterar(dados);
        return o;
    }

    /** Os códigos do Audesp precisam estar em uso hoje (Tabelas, Listas do sistema); o que a obra já tinha continua. */
    private void conferirListas(Obra.Dados d, Obra o) {
        conferir(ListaSistema.AUDESP_CATEGORIA, d.categoria(), o == null ? null : o.getCategoria(),
                "Escolha se é obra ou serviço de engenharia.");
        conferir(ListaSistema.AUDESP_TIPO_OBJETO, d.tipoObjeto(), o == null ? null : o.getTipoObjeto(),
                "Tipo de objeto do contrato inválido.");
        conferir(ListaSistema.AUDESP_TIPO_CONTRATO, d.tipoContrato(), o == null ? null : o.getTipoContrato(),
                "Tipo de contrato inválido.");
        conferir(ListaSistema.AUDESP_TIPO_OBRA_SERVICO, d.tipoObraServico(), o == null ? null : o.getTipoObraServico(),
                "Escolha o tipo de obra ou serviço de engenharia.");
        conferir(ListaSistema.AUDESP_REGIME_EXECUCAO, d.regimeExecucao(), o == null ? null : o.getRegimeExecucao(),
                "Escolha o regime de execução.");
        if (d.areaAtuacao() != null) {
            conferir(ListaSistema.AUDESP_AREA_ATUACAO, d.areaAtuacao(), o == null ? null : o.getAreaAtuacao(),
                    "Área de atuação inválida.");
        }
        if (d.fonteRecursoAudesp() != null) {
            conferir(ListaSistema.AUDESP_FONTE_RECURSO, d.fonteRecursoAudesp(), o == null ? null : o.getFonteRecursoAudesp(),
                    "Fonte de recursos do Audesp inválida.");
        }
    }

    private void conferir(ListaSistema lista, Integer codigo, Integer anterior, String recusa) {
        listas.exigir(lista, codigo, anterior, null, recusa);
    }

    public void excluir(Long id) {
        Obra o = obra(id);
        if (envios.existsByObraId(id)) {
            throw new RegraNegocioException("A obra já tem arquivos enviados ao TCE-SP e não pode ser excluída.");
        }
        situacoes.deleteAll(situacoes.historico(id));
        obras.delete(o);
    }

    // ---------- Situações ----------

    @Transactional(readOnly = true)
    public List<SituacaoObra> historico(Long obraId) {
        obra(obraId);
        return situacoes.historico(obraId);
    }

    public SituacaoObra incluirSituacao(Long obraId, int codigo, LocalDate data, LocalDate dataParalisacao,
                                        String motivo) {
        Obra o = obra(obraId);
        List<SituacaoObra> anteriores = situacoes.historico(obraId);
        if (!anteriores.isEmpty()) {
            SituacaoObra ultima = anteriores.getFirst();
            if (DominiosAudesp.encerrada(ultima.getCodigo()) && !data.isBefore(ultima.getDataSituacao())) {
                throw new RegraNegocioException("A obra já está encerrada. Para corrigir, exclua a situação de encerramento.");
            }
        }
        String nome = listas.exigir(ListaSistema.AUDESP_SITUACAO_OBRA, codigo, null, data,
                "Situação da obra inválida: " + codigo + ".");
        return situacoes.save(new SituacaoObra(o, codigo, nome, data, dataParalisacao, motivo));
    }

    public void excluirSituacao(Long obraId, Long situacaoId) {
        SituacaoObra s = situacoes.findById(situacaoId)
                .filter(x -> x.getObra().getId().equals(obraId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Situação não encontrada."));
        situacoes.delete(s);
    }
}
