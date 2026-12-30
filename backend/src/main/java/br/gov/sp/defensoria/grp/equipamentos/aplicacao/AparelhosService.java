package br.gov.sp.defensoria.grp.equipamentos.aplicacao;

import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.regras.ListaSistema;
import br.gov.sp.defensoria.grp.comum.regras.ListasDoSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegrasDoSistema;
import br.gov.sp.defensoria.grp.equipamentos.dominio.Aparelho;
import br.gov.sp.defensoria.grp.equipamentos.dominio.EntregaAparelho;
import br.gov.sp.defensoria.grp.equipamentos.dominio.SituacaoAparelho;
import br.gov.sp.defensoria.grp.equipamentos.infra.AparelhoRepository;
import br.gov.sp.defensoria.grp.unidades.UnidadesDaDefensoria;
import java.time.LocalDate;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Celulares e modems: cadastro, entregas, devoluções e termos. */
@Service
@Transactional
public class AparelhosService {

    /** Termo pronto para baixar. */
    public record Termo(String nome, byte[] conteudo) {
    }

    private final AparelhoRepository aparelhos;
    private final UnidadesDaDefensoria unidades;
    private final ListasDoSistema listas;
    private final RegrasDoSistema regras;
    private final Termos termos;

    AparelhosService(AparelhoRepository aparelhos, UnidadesDaDefensoria unidades, ListasDoSistema listas, RegrasDoSistema regras,
                     Termos termos) {
        this.aparelhos = aparelhos;
        this.unidades = unidades;
        this.listas = listas;
        this.regras = regras;
        this.termos = termos;
    }

    @Transactional(readOnly = true)
    public Aparelho aparelho(Long id) {
        return aparelhos.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Aparelho não encontrado."));
    }

    private Aparelho travar(Long id) {
        return aparelhos.travar(id).orElseThrow(() -> new RecursoNaoEncontradoException("Aparelho não encontrado."));
    }

    public Aparelho incluir(Aparelho.Dados d) {
        exigirOperadora(d, null);
        Aparelho a = new Aparelho(d, confereImei());
        conferirRepetidos(a);
        return aparelhos.save(a);
    }

    public Aparelho alterar(Long id, Aparelho.Dados d) {
        Aparelho a = travar(id);
        exigirOperadora(d, a.getOperadora());
        a.alterar(d, confereImei());
        conferirRepetidos(a);
        a.entregaAberta().ifPresent(e -> refazerNaoAssinados(e, e.getSei(), e.getSeiDevolucao()));
        return a;
    }

    private boolean confereImei() {
        return RegraSistema.EXIGE.equals(regras.valor(RegraSistema.EQUIPAMENTO_CONFERE_IMEI, LocalDate.now()));
    }

    private void exigirOperadora(Aparelho.Dados d, String anterior) {
        if (d.operadora() != null && !d.operadora().isBlank()) {
            listas.exigir(ListaSistema.EQUIPAMENTO_OPERADORA, d.operadora(), anterior, null, "Escolha a operadora na lista.");
        }
    }

    /** IMEI de outro aparelho ou linha que ainda está em outro. */
    private void conferirRepetidos(Aparelho a) {
        aparelhos.comImei(Stream.of(a.getImei(), a.getImei2()).filter(Objects::nonNull).toList()).stream()
                .filter(o -> !Objects.equals(o.getId(), a.getId())).findFirst().ifPresent(o -> {
                    throw new RegraNegocioException("Já existe um " + o.getEspecie().nome() + " com esse IMEI: " + o.getModelo() + ", " + o.getImei() + ".");
                });
        if (a.getLinha() != null && a.getSituacao().ocupaLinha()) {
            aparelhos.findByLinha(a.getLinha()).stream()
                    .filter(o -> !Objects.equals(o.getId(), a.getId()) && o.getSituacao().ocupaLinha()).findFirst().ifPresent(o -> {
                        throw new RegraNegocioException("A linha " + Termos.linha(a.getLinha()) + " está no " + o.getEspecie().nome() + " "
                                + o.getModelo() + ", IMEI " + o.getImei() + ". Tire a linha de lá antes.");
                    });
        }
    }

    public Aparelho mudarSituacao(Long id, SituacaoAparelho nova, String motivo) {
        Aparelho a = travar(id);
        a.mudarSituacao(nova, motivo);
        conferirRepetidos(a);
        return a;
    }

    public void excluir(Long id) {
        Aparelho a = travar(id);
        if (!a.getEntregas().isEmpty()) {
            throw new RegraNegocioException("O aparelho já foi entregue e tem histórico. Para tirá-lo de uso, mude a situação para baixado.");
        }
        aparelhos.delete(a);
    }

    // ---------- Entregas ----------

    public Aparelho entregar(Long id, EntregaAparelho.Dados d) {
        Aparelho a = travar(id);
        unidades.exigirUnidade(d.unidadeId(), null);
        termos.refazerRecebimento(a.entregar(d));
        // a entrega já entra na resposta com o número e com quem registrou
        aparelhos.flush();
        return a;
    }

    public Aparelho alterarEntrega(Long entregaId, EntregaAparelho.Dados d) {
        return naEntrega(entregaId, (a, e) -> {
            unidades.exigirUnidade(d.unidadeId(), e.getUnidadeId());
            String sei = e.getSei();
            String seiDevolucao = e.getSeiDevolucao();
            a.alterarEntrega(e, d);
            refazerNaoAssinados(e, sei, seiDevolucao);
        });
    }

    /** O termo com número do SEI já foi assinado e fica como estava antes desta gravação. */
    private void refazerNaoAssinados(EntregaAparelho e, String seiAntes, String seiDevolucaoAntes) {
        if (seiAntes == null) {
            termos.refazerRecebimento(e);
        }
        if (seiDevolucaoAntes == null) {
            termos.refazerDevolucao(e);
        }
    }

    public Aparelho devolver(Long entregaId, EntregaAparelho.Devolucao d, SituacaoAparelho destino) {
        return naEntrega(entregaId, (a, e) -> {
            a.encerrarEntrega(e, d, destino);
            termos.refazerDevolucao(e);
        });
    }

    public Aparelho alterarDevolucao(Long entregaId, EntregaAparelho.Devolucao d) {
        return naEntrega(entregaId, (a, e) -> {
            String sei = e.getSeiDevolucao();
            a.alterarDevolucao(e, d);
            if (sei == null) {
                termos.refazerDevolucao(e);
            }
        });
    }

    public Aparelho cancelarDevolucao(Long entregaId) {
        return naEntrega(entregaId, (a, e) -> {
            a.cancelarDevolucao(e);
            conferirRepetidos(a);
        });
    }

    public Aparelho excluirEntrega(Long entregaId) {
        return naEntrega(entregaId, Aparelho::excluirEntrega);
    }

    private Aparelho naEntrega(Long entregaId, BiConsumer<Aparelho, EntregaAparelho> acao) {
        Aparelho a = travar(aparelhos.daEntrega(entregaId).orElseThrow(AparelhosService::entregaNaoEncontrada));
        acao.accept(a, a.getEntregas().stream().filter(e -> e.getId().equals(entregaId)).findFirst()
                .orElseThrow(AparelhosService::entregaNaoEncontrada));
        aparelhos.flush();
        return a;
    }

    private static RecursoNaoEncontradoException entregaNaoEncontrada() {
        return new RecursoNaoEncontradoException("Entrega não encontrada.");
    }

    @Transactional(readOnly = true)
    public Termo termo(Long entregaId, boolean devolucao) {
        EntregaAparelho e = aparelhos.entrega(entregaId).orElseThrow(AparelhosService::entregaNaoEncontrada);
        String texto = devolucao ? e.getTermoDevolucao() : e.getTermoRecebimento();
        if (texto == null) {
            throw new RecursoNaoEncontradoException("Esta entrega não tem termo de devolução.");
        }
        return new Termo("Termo de " + (devolucao ? "devolução" : "recebimento") + " - " + e.getResponsavel().replaceAll("[\\\\/:*?\"<>|]", " ")
                + ".docx", Termos.docx(texto));
    }
}
