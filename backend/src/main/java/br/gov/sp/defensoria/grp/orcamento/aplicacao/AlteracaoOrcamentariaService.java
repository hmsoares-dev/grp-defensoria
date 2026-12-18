package br.gov.sp.defensoria.grp.orcamento.aplicacao;

import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.UnidadeGestora;
import br.gov.sp.defensoria.grp.comum.UnidadeGestoraRepository;
import br.gov.sp.defensoria.grp.orcamento.aplicacao.SaldoDotacoesService.Valores;
import br.gov.sp.defensoria.grp.orcamento.dominio.AlteracaoOrcamentaria;
import br.gov.sp.defensoria.grp.orcamento.dominio.ClassificacaoDespesa;
import br.gov.sp.defensoria.grp.orcamento.dominio.DotacaoInicial;
import br.gov.sp.defensoria.grp.orcamento.dominio.ItemAlteracao;
import br.gov.sp.defensoria.grp.orcamento.dominio.Loa;
import br.gov.sp.defensoria.grp.orcamento.dominio.OperacaoAlteracao;
import br.gov.sp.defensoria.grp.orcamento.infra.AlteracaoOrcamentariaRepository;
import br.gov.sp.defensoria.grp.orcamento.infra.ClassificacaoDespesaRepository;
import br.gov.sp.defensoria.grp.orcamento.infra.DotacaoInicialRepository;
import br.gov.sp.defensoria.grp.orcamento.infra.LoaRepository;
import br.gov.sp.defensoria.grp.receita.ReceitaParaOrcamento;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.AuditorAware;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Créditos adicionais e remanejamentos: rascunho, itens (acréscimos e reduções) e efetivação. */
@Service
@Transactional
public class AlteracaoOrcamentariaService {

    private final LoaRepository loas;
    private final AlteracaoOrcamentariaRepository alteracoes;
    private final DotacaoInicialRepository dotacoes;
    private final ClassificacaoDespesaRepository classificacoes;
    private final UnidadeGestoraRepository unidades;
    private final ReceitaParaOrcamento receita;
    private final SaldoDotacoesService saldos;
    private final AuditorAware<String> auditor;
    private final Clock relogio = Clock.systemDefaultZone();

    public AlteracaoOrcamentariaService(LoaRepository loas, AlteracaoOrcamentariaRepository alteracoes,
                                        DotacaoInicialRepository dotacoes, ClassificacaoDespesaRepository classificacoes,
                                        UnidadeGestoraRepository unidades, ReceitaParaOrcamento receita,
                                        SaldoDotacoesService saldos, AuditorAware<String> auditor) {
        this.loas = loas;
        this.alteracoes = alteracoes;
        this.dotacoes = dotacoes;
        this.classificacoes = classificacoes;
        this.unidades = unidades;
        this.receita = receita;
        this.saldos = saldos;
        this.auditor = auditor;
    }

    @Transactional(readOnly = true)
    public List<AlteracaoOrcamentaria> listar(int exercicio) {
        return loas.findByExercicio((short) exercicio).map(l -> alteracoes.daLoa(l.getId())).orElse(List.of());
    }

    @Transactional(readOnly = true)
    public AlteracaoOrcamentaria obter(Long id) {
        return alteracao(id);
    }

    public AlteracaoOrcamentaria criar(int exercicio, AlteracaoOrcamentaria.Dados d) {
        Loa loa = loas.findByExercicio((short) exercicio)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Não há LOA cadastrada para " + exercicio + "."));
        return alteracoes.save(new AlteracaoOrcamentaria(loa, alteracoes.ultimoNumero(loa.getId()) + 1, d));
    }

    public AlteracaoOrcamentaria alterar(Long id, AlteracaoOrcamentaria.Dados d) {
        AlteracaoOrcamentaria a = alteracao(id);
        a.alterar(d);
        return a;
    }

    public void excluir(Long id) {
        AlteracaoOrcamentaria a = alteracao(id);
        a.exigirRascunho();
        alteracoes.delete(a);
    }

    // ---------- Itens ----------

    /** Item numa dotação existente (dotacaoId) ou numa dotação nova (classificação completa). */
    public record NovoItem(OperacaoAlteracao operacao, Long dotacaoId, Long unidadeGestoraId, Long funcaoId,
                           Long subfuncaoId, Long programaId, Long acaoId, Long naturezaId, Long fonteId,
                           BigDecimal valor) {
    }

    public ItemAlteracao incluirItem(Long alteracaoId, NovoItem n) {
        AlteracaoOrcamentaria a = alteracao(alteracaoId);
        ItemAlteracao item;
        if (n.dotacaoId() != null) {
            DotacaoInicial d = dotacoes.findById(n.dotacaoId())
                    .orElseThrow(() -> new RecursoNaoEncontradoException("Dotação não encontrada."));
            item = ItemAlteracao.naDotacao(n.operacao(), d, n.valor());
        } else {
            if (n.operacao() != OperacaoAlteracao.ACRESCIMO) {
                throw new RegraNegocioException("Só dá para reduzir uma dotação que já existe: escolha a dotação.");
            }
            if (n.unidadeGestoraId() == null || n.funcaoId() == null || n.subfuncaoId() == null || n.programaId() == null
                    || n.acaoId() == null || n.naturezaId() == null || n.fonteId() == null) {
                throw new RegraNegocioException("Escolha a dotação ou informe a classificação completa da dotação nova "
                        + "(UG, função, subfunção, programa, ação, natureza e fonte).");
            }
            UnidadeGestora ug = unidades.findById(n.unidadeGestoraId())
                    .orElseThrow(() -> new RecursoNaoEncontradoException("Unidade Gestora não encontrada."));
            if (!ug.disponivelEm(UnidadeGestora.UsoModulo.ORCAMENTO)) {
                throw new RegraNegocioException("Unidade Gestora inativa ou não liberada para o módulo Orçamento.");
            }
            receita.fonte(n.fonteId()).orElseThrow(() -> new RecursoNaoEncontradoException("Fonte de recurso não encontrada."));
            exigirDotacaoInexistente(a.getLoa(), n.unidadeGestoraId(), n.funcaoId(), n.subfuncaoId(), n.programaId(),
                    n.acaoId(), n.naturezaId(), n.fonteId());
            item = ItemAlteracao.novaDotacao(ug, classificacao(n.funcaoId()), classificacao(n.subfuncaoId()),
                    classificacao(n.programaId()), classificacao(n.acaoId()), classificacao(n.naturezaId()),
                    n.fonteId(), n.valor());
        }
        a.adicionar(item);
        alteracoes.flush();
        return item;
    }

    public ItemAlteracao alterarValorItem(Long alteracaoId, Long itemId, BigDecimal valor) {
        ItemAlteracao item = alteracao(alteracaoId).getItens().stream().filter(i -> i.getId().equals(itemId)).findFirst()
                .orElseThrow(() -> new RecursoNaoEncontradoException("Item não encontrado nesta alteração."));
        item.alterarValor(valor);
        return item;
    }

    public void excluirItem(Long alteracaoId, Long itemId) {
        alteracao(alteracaoId).remover(itemId);
    }

    // ---------- Efetivação ----------

    public AlteracaoOrcamentaria efetivar(Long id) {
        AlteracaoOrcamentaria a = alteracao(id);
        List<DotacaoInicial> reduzidas = a.getItens().stream()
                .filter(i -> i.getOperacao() == OperacaoAlteracao.REDUCAO).map(ItemAlteracao::getDotacao).toList();
        Map<Long, BigDecimal> disponivel = new HashMap<>();
        saldos.valores(reduzidas).forEach((dotacaoId, v) -> disponivel.put(dotacaoId, v.disponivel()));
        a.validarParaEfetivar(disponivel);
        for (ItemAlteracao i : a.getItens()) {
            if (i.isDotacaoNova()) {
                exigirDotacaoInexistente(a.getLoa(), i.getUnidadeGestora().getId(), i.getFuncao().getId(),
                        i.getSubfuncao().getId(), i.getPrograma().getId(), i.getAcao().getId(), i.getNatureza().getId(),
                        i.getFonteId());
                i.dotacaoCriada(dotacoes.save(DotacaoInicial.criadaPor(a, i)));
            }
        }
        a.marcarEfetivada(auditor.getCurrentAuditor().orElse("sistema"), Instant.now(relogio));
        return a;
    }

    /** Valores atuais das dotações dos itens (para mostrar o saldo antes de efetivar). */
    @Transactional(readOnly = true)
    public Map<Long, Valores> valoresDosItens(AlteracaoOrcamentaria a) {
        return saldos.valores(a.getItens().stream().map(ItemAlteracao::getDotacao).filter(d -> d != null).toList());
    }

    private void exigirDotacaoInexistente(Loa loa, Long ug, Long funcao, Long subfuncao, Long programa, Long acao,
                                          Long natureza, Long fonte) {
        if (dotacoes.existsByLoaIdAndUnidadeGestoraIdAndFuncaoIdAndSubfuncaoIdAndProgramaIdAndAcaoIdAndNaturezaIdAndFonteId(
                loa.getId(), ug, funcao, subfuncao, programa, acao, natureza, fonte)) {
            throw new RegraNegocioException("Já existe dotação com essa UG, programa de trabalho, natureza e fonte: "
                    + "escolha a dotação existente em vez de criar uma nova.");
        }
    }

    private AlteracaoOrcamentaria alteracao(Long id) {
        return alteracoes.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Alteração orçamentária não encontrada."));
    }

    private ClassificacaoDespesa classificacao(Long id) {
        return classificacoes.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Classificação da despesa não encontrada."));
    }
}
