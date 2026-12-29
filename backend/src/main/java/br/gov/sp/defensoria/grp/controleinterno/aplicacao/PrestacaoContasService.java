package br.gov.sp.defensoria.grp.controleinterno.aplicacao;

import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.UnidadeGestora;
import br.gov.sp.defensoria.grp.comum.UnidadeGestoraRepository;
import br.gov.sp.defensoria.grp.comum.regras.ListaSistema;
import br.gov.sp.defensoria.grp.comum.regras.ListasDoSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegrasDoSistema;
import br.gov.sp.defensoria.grp.controleinterno.dominio.ItemPrestacao;
import br.gov.sp.defensoria.grp.controleinterno.dominio.PrestacaoContas;
import br.gov.sp.defensoria.grp.controleinterno.infra.PrestacaoContasRepository;
import java.time.LocalDate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Prestação de contas anual: a lista de documentos de cada exercício e Unidade Gestora, do início ao envio. */
@Service
@Transactional
public class PrestacaoContasService {

    private final PrestacaoContasRepository prestacoes;
    private final UnidadeGestoraRepository ugs;
    private final ControleInternoService controle;
    private final ListasDoSistema listas;
    private final RegrasDoSistema regras;

    PrestacaoContasService(PrestacaoContasRepository prestacoes, UnidadeGestoraRepository ugs, ControleInternoService controle,
                           ListasDoSistema listas, RegrasDoSistema regras) {
        this.prestacoes = prestacoes;
        this.ugs = ugs;
        this.controle = controle;
        this.listas = listas;
        this.regras = regras;
    }

    @Transactional(readOnly = true)
    public PrestacaoContas prestacao(Long id) {
        return prestacoes.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Prestação de contas não encontrada."));
    }

    /** Copia a lista de documentos em uso hoje e calcula o prazo pela regra em vigor hoje. */
    public PrestacaoContas iniciar(Integer exercicio, Long unidadeGestoraId) {
        if (exercicio == null || unidadeGestoraId == null) {
            throw new RegraNegocioException("Informe o exercício e a Unidade Gestora.");
        }
        UnidadeGestora ug = ugs.findById(unidadeGestoraId).filter(UnidadeGestora::isAtiva)
                .orElseThrow(() -> new RegraNegocioException("Escolha a Unidade Gestora na lista."));
        if (prestacoes.existsByExercicioAndUnidadeGestoraId(exercicio, unidadeGestoraId)) {
            throw new RegraNegocioException("A prestação de contas de " + exercicio + " desta Unidade Gestora já foi iniciada.");
        }
        LocalDate hoje = LocalDate.now();
        LocalDate prazo = LocalDate.of(exercicio, 12, 31).plusDays(regras.inteiro(RegraSistema.TCE_PRESTACAO_PRAZO, hoje));
        return prestacoes.save(new PrestacaoContas(exercicio, ug, prazo, listas.emUso(ListaSistema.TCE_DOCUMENTO_PRESTACAO, hoje)));
    }

    public PrestacaoContas alterar(Long id, Long processoId, PrestacaoContas.Dados d) {
        PrestacaoContas p = prestacao(id);
        p.alterar(processoId == null ? null : controle.processo(processoId), d);
        return p;
    }

    public PrestacaoContas enviar(Long id, LocalDate data, String protocolo) {
        PrestacaoContas p = prestacao(id);
        p.enviar(data, protocolo, RegraSistema.EXIGE.equals(regras.valor(RegraSistema.TCE_PRESTACAO_COMPLETA, LocalDate.now())));
        return p;
    }

    public PrestacaoContas reabrir(Long id, String motivo) {
        PrestacaoContas p = prestacao(id);
        p.reabrir(motivo);
        return p;
    }

    public void excluir(Long id) {
        PrestacaoContas p = prestacao(id);
        p.exigirEmPreparacao();
        prestacoes.delete(p);
    }

    public PrestacaoContas incluirItem(Long id, String nome) {
        PrestacaoContas p = prestacao(id);
        p.incluirItem(nome);
        // já entra na resposta com o id
        prestacoes.flush();
        return p;
    }

    public PrestacaoContas alterarItem(Long id, Long itemId, ItemPrestacao.Dados d) {
        PrestacaoContas p = prestacao(id);
        item(p, itemId).alterar(d);
        return p;
    }

    public PrestacaoContas excluirItem(Long id, Long itemId) {
        PrestacaoContas p = prestacao(id);
        p.excluirItem(item(p, itemId));
        return p;
    }

    private static ItemPrestacao item(PrestacaoContas p, Long id) {
        return p.getItens().stream().filter(i -> i.getId().equals(id)).findFirst()
                .orElseThrow(() -> new RecursoNaoEncontradoException("Documento não encontrado."));
    }
}
