package br.gov.sp.defensoria.grp.orcamento.aplicacao;

import br.gov.sp.defensoria.grp.comum.ConfirmacaoNecessariaException;
import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.TravaDeSaldo;
import br.gov.sp.defensoria.grp.comum.UnidadeGestora;
import br.gov.sp.defensoria.grp.comum.UnidadeGestoraRepository;
import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegrasDoSistema;
import br.gov.sp.defensoria.grp.orcamento.ExecucaoDaDespesa;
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
import br.gov.sp.defensoria.grp.receita.ReceitaParaOrcamento.Fonte;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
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
    private final TravaDeSaldo trava;
    private final ExecucaoDaDespesa execucao;
    private final AuditorAware<String> auditor;
    private final RegrasDoSistema regras;
    private final Clock relogio = Clock.systemDefaultZone();

    public AlteracaoOrcamentariaService(LoaRepository loas, AlteracaoOrcamentariaRepository alteracoes,
                                        DotacaoInicialRepository dotacoes, ClassificacaoDespesaRepository classificacoes,
                                        UnidadeGestoraRepository unidades, ReceitaParaOrcamento receita,
                                        SaldoDotacoesService saldos, TravaDeSaldo trava, ExecucaoDaDespesa execucao,
                                        AuditorAware<String> auditor, RegrasDoSistema regras) {
        this.regras = regras;
        this.loas = loas;
        this.alteracoes = alteracoes;
        this.dotacoes = dotacoes;
        this.classificacoes = classificacoes;
        this.unidades = unidades;
        this.receita = receita;
        this.saldos = saldos;
        this.trava = trava;
        this.execucao = execucao;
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
        trava.travar(AlteracaoOrcamentaria.TABELA, id);
        AlteracaoOrcamentaria a = alteracao(id);
        a.alterar(d);
        return a;
    }

    public void excluir(Long id) {
        trava.travar(AlteracaoOrcamentaria.TABELA, id);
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
        trava.travar(AlteracaoOrcamentaria.TABELA, alteracaoId);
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
        trava.travar(AlteracaoOrcamentaria.TABELA, alteracaoId);
        ItemAlteracao item = alteracao(alteracaoId).getItens().stream().filter(i -> i.getId().equals(itemId)).findFirst()
                .orElseThrow(() -> new RecursoNaoEncontradoException("Item não encontrado nesta alteração."));
        item.alterarValor(valor);
        return item;
    }

    public void excluirItem(Long alteracaoId, Long itemId) {
        trava.travar(AlteracaoOrcamentaria.TABELA, alteracaoId);
        alteracao(alteracaoId).remover(itemId);
    }

    // ---------- Efetivação ----------

    /**
     * Faz a alteração valer. As dotações reduzidas ficam seguras até o fim, para nenhum empenho gastar o saldo
     * que está saindo delas.
     *
     * @param justificativaFontes por que a fonte de recurso pode ser trocada; nula quando ainda não foi perguntado
     */
    public AlteracaoOrcamentaria efetivar(Long id, String justificativaFontes) {
        trava.travar(AlteracaoOrcamentaria.TABELA, id);
        AlteracaoOrcamentaria a = alteracao(id);
        List<DotacaoInicial> reduzidas = a.getItens().stream()
                .filter(i -> i.getOperacao() == OperacaoAlteracao.REDUCAO).map(ItemAlteracao::getDotacao).toList();
        trava.travar(DotacaoInicial.TABELA, reduzidas.stream().map(DotacaoInicial::getId).toList());
        Map<Long, BigDecimal> disponivel = new HashMap<>();
        saldos.valores(reduzidas).forEach((dotacaoId, v) -> disponivel.put(dotacaoId, v.disponivel()));
        a.validarParaEfetivar(disponivel);
        conferirFontes(a, justificativaFontes);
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

    /**
     * Desfaz a efetivação. As dotações que perdem valor não podem já ter gasto esse valor, e a dotação criada pela
     * alteração (crédito especial) deixa de existir.
     */
    public AlteracaoOrcamentaria reabrir(Long id) {
        trava.travar(AlteracaoOrcamentaria.TABELA, id);
        AlteracaoOrcamentaria a = alteracao(id);
        a.reabrir();
        List<ItemAlteracao> acrescimos = a.getItens().stream()
                .filter(i -> i.getOperacao() == OperacaoAlteracao.ACRESCIMO).toList();
        List<DotacaoInicial> acrescidas = acrescimos.stream().map(ItemAlteracao::getDotacao).toList();
        trava.travar(DotacaoInicial.TABELA, acrescidas.stream().map(DotacaoInicial::getId).toList());
        alteracoes.flush();
        // A alteração já não conta: o disponível é o que sobra sem ela
        saldos.valores(acrescidas).forEach((dotacaoId, v) -> {
            if (v.disponivel().signum() < 0) {
                String dotacao = acrescidas.stream().filter(d -> d.getId().equals(dotacaoId)).findFirst().orElseThrow()
                        .getProgramaTrabalho();
                throw new RegraNegocioException("A dotação " + dotacao + " já usou o valor desta alteração: sem ela, faltariam "
                        + AlteracaoOrcamentaria.moeda(v.disponivel().negate()) + ". Anule ou exclua empenhos dessa dotação antes.");
            }
        });
        for (ItemAlteracao i : acrescimos) {
            if (!i.isDotacaoNova()) {
                continue;
            }
            DotacaoInicial criada = i.getDotacao();
            i.dotacaoDesfeita();
            alteracoes.flush();
            if (alteracoes.existeItemNaDotacao(criada.getId()) || !execucao.empenhosDaDotacao(criada.getId()).isEmpty()) {
                throw new RegraNegocioException("A dotação " + criada.getProgramaTrabalho() + ", criada por esta alteração, "
                        + "tem empenho ou está em outra alteração. Resolva isso antes de reabrir.");
            }
            dotacoes.delete(criada);
        }
        dotacoes.flush();
        return a;
    }

    /**
     * O dinheiro de uma fonte só pode voltar para a mesma fonte (o vínculo do recurso acompanha a despesa). Trocar
     * exige uma norma que autorize: quem efetiva confirma e explica, e a explicação fica na alteração. O Administrador
     * pode bloquear a troca em Tabelas.
     */
    private void conferirFontes(AlteracaoOrcamentaria a, String justificativaFontes) {
        Map<Long, BigDecimal> diferenca = a.diferencaPorFonte();
        if (diferenca.isEmpty()) {
            return;
        }
        boolean aceita = RegraSistema.ACEITA.equals(regras.valor(RegraSistema.ORCAMENTO_TROCA_DE_FONTE, LocalDate.now(relogio)));
        if (aceita && justificativaFontes != null) {
            a.justificarFontes(justificativaFontes);
            return;
        }
        Map<Long, String> codigos = receita.fontes(diferenca.keySet()).stream()
                .collect(Collectors.toMap(Fonte::id, Fonte::codigo));
        String detalhe = diferenca.entrySet().stream()
                .map(f -> "a fonte " + codigos.getOrDefault(f.getKey(), "?") + (f.getValue().signum() < 0 ? " perde " : " ganha ")
                        + AlteracaoOrcamentaria.moeda(f.getValue().abs()))
                .collect(Collectors.joining("; "));
        if (!aceita) {
            throw new RegraNegocioException("Esta alteração troca a fonte de recurso: " + detalhe + ". O valor reduzido "
                    + "numa fonte deve ser acrescido na mesma fonte. Corrija os itens para efetivar.");
        }
        throw new ConfirmacaoNecessariaException("Esta alteração troca a fonte de recurso: " + detalhe + ". O valor "
                + "reduzido numa fonte deve ser acrescido na mesma fonte. Corrija os itens ou, se houver norma que "
                + "autorize a troca, justifique para efetivar.");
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
