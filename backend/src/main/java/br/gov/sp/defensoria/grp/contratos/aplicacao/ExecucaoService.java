package br.gov.sp.defensoria.grp.contratos.aplicacao;

import br.gov.sp.defensoria.grp.comum.Liberacao;
import br.gov.sp.defensoria.grp.comum.NumeroDocumento;
import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.Trava;
import br.gov.sp.defensoria.grp.comum.UnidadeGestora;
import br.gov.sp.defensoria.grp.comum.UnidadeGestora.UsoModulo;
import br.gov.sp.defensoria.grp.comum.UnidadeGestoraRepository;
import br.gov.sp.defensoria.grp.comum.acesso.Area;
import br.gov.sp.defensoria.grp.comum.regras.ListaSistema;
import br.gov.sp.defensoria.grp.comum.regras.ListasDoSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegrasDoSistema;
import br.gov.sp.defensoria.grp.contratos.dominio.Contrato;
import br.gov.sp.defensoria.grp.contratos.dominio.DespesaSemContrato;
import br.gov.sp.defensoria.grp.contratos.dominio.Empenho;
import br.gov.sp.defensoria.grp.contratos.dominio.Fornecedor;
import br.gov.sp.defensoria.grp.contratos.dominio.MovimentoExecucao;
import br.gov.sp.defensoria.grp.contratos.dominio.NotaLancamento;
import br.gov.sp.defensoria.grp.contratos.dominio.Pagamento;
import br.gov.sp.defensoria.grp.contratos.dominio.ProcessoFinanceiro;
import br.gov.sp.defensoria.grp.contratos.dominio.ProgramacaoDesembolso;
import br.gov.sp.defensoria.grp.contratos.dominio.TributoRetencao;
import br.gov.sp.defensoria.grp.contratos.fiscalizacao.AtestesParaPagamento;
import br.gov.sp.defensoria.grp.contratos.fiscalizacao.AtestesParaPagamento.AtesteParaPagar;
import br.gov.sp.defensoria.grp.contratos.infra.ContratoRepository;
import br.gov.sp.defensoria.grp.contratos.infra.DespesaSemContratoRepository;
import br.gov.sp.defensoria.grp.contratos.infra.EmpenhoRepository;
import br.gov.sp.defensoria.grp.contratos.infra.FornecedorRepository;
import br.gov.sp.defensoria.grp.contratos.infra.MovimentoExecucaoRepository;
import br.gov.sp.defensoria.grp.contratos.infra.NotaLancamentoRepository;
import br.gov.sp.defensoria.grp.contratos.infra.PagamentoRepository;
import br.gov.sp.defensoria.grp.contratos.infra.ProgramacaoDesembolsoRepository;
import br.gov.sp.defensoria.grp.contratos.infra.TravaExecucao;
import br.gov.sp.defensoria.grp.contratos.infra.TributoRetencaoRepository;
import br.gov.sp.defensoria.grp.orcamento.OrcamentoParaContratos;
import br.gov.sp.defensoria.grp.orcamento.OrcamentoParaContratos.Dotacao;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Etapa 3 do módulo de Contratos: execução financeira (empenho, nota de lançamento,
 * programação de desembolso e pagamento), digitada no GRP e ligada à dotação da LOA.
 * Toda gravação começa pela trava, antes de carregar qualquer registro: ver {@link TravaExecucao}.
 */
@Service
@Transactional
public class ExecucaoService {

    private final ContratoRepository contratos;
    private final DespesaSemContratoRepository despesas;
    private final EmpenhoRepository empenhos;
    private final NotaLancamentoRepository notas;
    private final ProgramacaoDesembolsoRepository programacoes;
    private final PagamentoRepository pagamentos;
    private final FornecedorRepository fornecedores;
    private final UnidadeGestoraRepository unidades;
    private final OrcamentoParaContratos orcamento;
    private final TravaExecucao trava;
    private final AtestesParaPagamento atestes;
    private final MovimentoExecucaoRepository movimentos;
    private final TributoRetencaoRepository tributos;
    private final RegrasDoSistema regras;
    private final ListasDoSistema listas;

    public ExecucaoService(ContratoRepository contratos, DespesaSemContratoRepository despesas, EmpenhoRepository empenhos, NotaLancamentoRepository notas,
                           ProgramacaoDesembolsoRepository programacoes, PagamentoRepository pagamentos,
                           FornecedorRepository fornecedores, UnidadeGestoraRepository unidades,
                           OrcamentoParaContratos orcamento, TravaExecucao trava,
                           AtestesParaPagamento atestes, MovimentoExecucaoRepository movimentos,
                           TributoRetencaoRepository tributos, RegrasDoSistema regras,
                           ListasDoSistema listas) {
        this.listas = listas;
        this.tributos = tributos;
        this.regras = regras;
        this.contratos = contratos;
        this.despesas = despesas;
        this.empenhos = empenhos;
        this.notas = notas;
        this.programacoes = programacoes;
        this.pagamentos = pagamentos;
        this.fornecedores = fornecedores;
        this.unidades = unidades;
        this.orcamento = orcamento;
        this.trava = trava;
        this.atestes = atestes;
        this.movimentos = movimentos;
    }

    private static String moeda(BigDecimal v) {
        return NumberFormat.getCurrencyInstance(Locale.of("pt", "BR")).format(v).replace('\u00a0', ' ');
    }

    private static <T> BigDecimal soma(Collection<T> itens, Function<T, BigDecimal> valor) {
        return itens.stream().map(valor).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    // ---------- Consulta ----------

    /**
     * Tudo o que a aba "Execução financeira" mostra, com as dotações já resolvidas.
     * atestes: faturas do contrato ou da despesa, atestadas ou não.
     * limite: valor atualizado do contrato; null na despesa sem contrato (sem teto).
     */
    public record Execucao(BigDecimal limite, List<Empenho> empenhos, List<NotaLancamento> notas,
                           List<ProgramacaoDesembolso> programacoes, List<Pagamento> pagamentos,
                           Map<Long, Dotacao> dotacoes, Map<Long, BigDecimal> empenhadoPorDotacao,
                           List<AtesteParaPagar> atestes, List<MovimentoExecucao> movimentos) {
    }

    @Transactional(readOnly = true)
    public Execucao execucao(Long contratoId) {
        Contrato c = contrato(contratoId);
        return montar(c, empenhos.findAllByContratoIdOrderByAnoAscNumeroAsc(contratoId), notas.doContrato(contratoId),
                programacoes.doContrato(contratoId), pagamentos.doContrato(contratoId),
                atestes.doContrato(contratoId), movimentos.findAllByContratoIdOrderByDataAscIdAsc(contratoId));
    }

    @Transactional(readOnly = true)
    public Execucao execucaoDespesa(Long despesaId) {
        DespesaSemContrato d = despesa(despesaId);
        return montar(d, empenhos.findAllByDespesaIdOrderByAnoAscNumeroAsc(despesaId), notas.daDespesa(despesaId),
                programacoes.daDespesa(despesaId), pagamentos.daDespesa(despesaId),
                atestes.daDespesa(despesaId), movimentos.findAllByDespesaIdOrderByDataAscIdAsc(despesaId));
    }

    private Execucao montar(ProcessoFinanceiro origem, List<Empenho> es, List<NotaLancamento> nls,
                            List<ProgramacaoDesembolso> pds, List<Pagamento> pags, List<AtesteParaPagar> ats,
                            List<MovimentoExecucao> movs) {
        var ids = es.stream().map(Empenho::getDotacaoId).collect(Collectors.toSet());
        Map<Long, Dotacao> dotacoes = orcamento.dotacoesPorId(ids).stream()
                .collect(Collectors.toMap(Dotacao::id, Function.identity()));
        Map<Long, BigDecimal> empenhado = new HashMap<>();
        if (!ids.isEmpty()) {
            for (Object[] linha : empenhos.empenhadoPorDotacao(ids)) {
                empenhado.put((Long) linha[0], (BigDecimal) linha[1]);
            }
        }
        return new Execucao(origem.limiteEmpenho(), es, nls, pds, pags, dotacoes, empenhado, ats, movs);
    }

    /** Dotação para o empenho, com quanto já foi empenhado nela (todos os contratos). */
    public record DotacaoComSaldo(Dotacao dotacao, BigDecimal empenhado) {
    }

    @Transactional(readOnly = true)
    public List<DotacaoComSaldo> dotacoesParaEmpenho(int ano, Long unidadeGestoraId) {
        List<Dotacao> lista = orcamento.dotacoes(ano, unidadeGestoraId);
        Map<Long, BigDecimal> empenhado = new HashMap<>();
        if (!lista.isEmpty()) {
            for (Object[] linha : empenhos.empenhadoPorDotacao(lista.stream().map(Dotacao::id).toList())) {
                empenhado.put((Long) linha[0], (BigDecimal) linha[1]);
            }
        }
        return lista.stream().map(d -> new DotacaoComSaldo(d, empenhado.getOrDefault(d.id(), BigDecimal.ZERO))).toList();
    }

    private Contrato contrato(Long id) {
        return contratos.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Contrato não encontrado."));
    }

    private DespesaSemContrato despesa(Long id) {
        return despesas.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Despesa sem contrato não encontrada."));
    }

    // ---------- Empenho ----------

    public record DadosEmpenho(Long unidadeGestoraId, int ano, String numero, java.time.LocalDate dataEmissao,
                               Long dotacaoId, Long fornecedorId, String processo, String notaReserva,
                               Map<Integer, BigDecimal> meses, String observacao) {
    }

    public Empenho incluirEmpenho(Long contratoId, DadosEmpenho d) {
        trava.doContrato(contratoId);
        return incluirEmpenho(contrato(contratoId), d);
    }

    public Empenho incluirEmpenhoDespesa(Long despesaId, DadosEmpenho d) {
        trava.daDespesa(despesaId);
        return incluirEmpenho(despesa(despesaId), d);
    }

    private Empenho incluirEmpenho(ProcessoFinanceiro c, DadosEmpenho d) {
        c.exigirAbertoParaEmpenho();
        orcamento.travarDotacao(d.dotacaoId());
        Empenho.Dados dados = resolver(d, null);
        if (empenhos.existsByUnidadeGestoraIdAndAnoAndNumero(d.unidadeGestoraId(), (short) d.ano(), dados.numero().trim().toUpperCase())) {
            throw new RegraNegocioException("Já existe o empenho " + d.ano() + "NE" + dados.numero().trim().toUpperCase() + " nessa Unidade Gestora.");
        }
        Empenho e = new Empenho(c, dados);
        exigirDentroDoLimite(c, e, null);
        exigirSaldoNaDotacao(e, null);
        return empenhos.save(e);
    }

    public Empenho alterarEmpenho(Long id, DadosEmpenho d) {
        trava.doEmpenho(id);
        orcamento.travarDotacao(d.dotacaoId());
        Empenho e = empenho(id);
        List<MovimentoExecucao> movs = movimentos.findAllByEmpenhoId(id);
        exigirSemMovimento(movs, e.getOrigem(), "O empenho " + e.numeroFormatado());
        Empenho.Dados dados = resolver(d, e);
        if (empenhos.existsByUnidadeGestoraIdAndAnoAndNumeroAndIdNot(d.unidadeGestoraId(), (short) d.ano(),
                dados.numero().trim().toUpperCase(), id)) {
            throw new RegraNegocioException("Já existe o empenho " + d.ano() + "NE" + dados.numero().trim().toUpperCase() + " nessa Unidade Gestora.");
        }
        List<NotaLancamento> nls = notas.findAllByEmpenhoId(id);
        if (!nls.isEmpty() && (!Objects.equals(e.getUnidadeGestora().getId(), d.unidadeGestoraId()) || e.getAno() != d.ano())) {
            liberarMudancaDeUgOuAno(e, d, nls);
        }
        e.alterar(dados);
        exigirMesesDosMovimentos(e, movs);
        for (int mes = 1; mes <= 12; mes++) {
            final int m = mes;
            BigDecimal liquidado = soma(nls.stream().filter(n -> n.getMesReferencia() == m).toList(), NotaLancamento::getValor);
            if (liquidado.compareTo(e.programadoNoMes(mes)) > 0) {
                throw new RegraNegocioException("No mês " + mes + " já foram liquidados " + moeda(liquidado)
                        + ": a programação do mês não pode ficar menor que isso.");
            }
        }
        exigirDentroDoLimite(e.getOrigem(), e, id);
        exigirSaldoNaDotacao(e, id);
        return e;
    }

    public void excluirEmpenho(Long id) {
        trava.doEmpenho(id);
        Empenho e = empenho(id);
        Cadeia cadeia = new Cadeia();
        cadeia.incluir(e);
        cadeia.liberar(e.getOrigem(), "O empenho " + e.numeroFormatado(),
                "O empenho tem nota de lançamento: exclua as notas antes ou anule o empenho.");
        cadeia.excluir();
        empenhos.delete(e);
    }

    /** As notas e programações vão junto para a nova Unidade Gestora: o número delas não pode repetir lá. */
    private void liberarMudancaDeUgOuAno(Empenho e, DadosEmpenho d, List<NotaLancamento> nls) {
        Liberacao.exigir(Trava.EMPENHO_COM_NOTA, area(e.getOrigem()),
                "Empenho com nota de lançamento não pode mudar de Unidade Gestora nem de ano.",
                "O empenho " + e.numeroFormatado() + " já tem nota de lançamento e vai mudar de Unidade Gestora ou de ano. "
                        + "As notas, programações e pagamentos dele vão junto.");
        for (NotaLancamento n : nls) {
            if (n.getData().isBefore(d.dataEmissao())) {
                throw new RegraNegocioException("A nota " + n.numeroFormatado() + " é anterior à nova data do empenho.");
            }
            if (notas.numeroUsado(d.unidadeGestoraId(), n.getAno(), n.getNumero(), n.getId())) {
                throw new RegraNegocioException("Já existe a nota " + n.numeroFormatado() + " na nova Unidade Gestora.");
            }
            for (ProgramacaoDesembolso p : programacoes.findAllByNotaLancamentoId(n.getId())) {
                if (programacoes.numeroUsado(d.unidadeGestoraId(), p.getAno(), p.getNumero(), p.getId())) {
                    throw new RegraNegocioException("Já existe a programação " + p.numeroFormatado() + " na nova Unidade Gestora.");
                }
            }
        }
    }

    /** O valor original do mês (vigente − reforços + anulações) não pode ficar negativo. */
    private static void exigirMesesDosMovimentos(Empenho e, List<MovimentoExecucao> movs) {
        for (int mes = 1; mes <= 12; mes++) {
            final short m = (short) mes;
            BigDecimal minimo = soma(movs, x -> {
                BigDecimal v = x.getMeses().getOrDefault(m, BigDecimal.ZERO);
                return x.getTipo() == MovimentoExecucao.Tipo.REFORCO ? v : v.negate();
            });
            if (e.programadoNoMes(mes).compareTo(minimo) < 0) {
                throw new RegraNegocioException("No mês " + mes + " o empenho já teve reforço de " + moeda(minimo)
                        + " (sem o que foi anulado): a programação do mês não pode ficar menor que isso.");
            }
        }
    }

    /**
     * O total empenhado no contrato não pode passar do valor atualizado (original + aditivos + reajustes).
     * Despesa sem contrato não tem teto: o limite é a dotação, que só avisa.
     */
    private void exigirDentroDoLimite(ProcessoFinanceiro origem, Empenho e, Long excetoId) {
        if (!(origem instanceof Contrato c)) {
            return;
        }
        BigDecimal outros = soma(empenhos.findAllByContratoIdOrderByAnoAscNumeroAsc(c.getId()).stream()
                .filter(x -> excetoId == null || !x.getId().equals(excetoId)).toList(), Empenho::getValor);
        BigDecimal total = outros.add(e.getValor());
        if (total.compareTo(c.getValorAtual()) > 0) {
            throw new RegraNegocioException("O total empenhado (" + moeda(total) + ") passaria do valor atualizado do contrato ("
                    + moeda(c.getValorAtual()) + ").");
        }
    }

    /**
     * Não se empenha além do crédito (Lei 4.320/64, art. 59): o total empenhado na dotação não pode passar da
     * dotação atualizada (LOA + créditos adicionais − reduções). Falta saldo? Abra um crédito no Orçamento.
     * O Administrador Geral pode passar, com justificativa (decisão de Henrique, 25/12/2026): a dotação fica excedida.
     */
    private void exigirSaldoNaDotacao(Empenho e, Long excetoId) {
        Dotacao dot = orcamento.dotacoesPorId(List.of(e.getDotacaoId())).stream().findFirst()
                .orElseThrow(() -> new RecursoNaoEncontradoException("Dotação não encontrada."));
        BigDecimal outros = empenhos.empenhadoNaDotacao(dot.id(), excetoId == null ? -1L : excetoId);
        BigDecimal disponivel = dot.valor().subtract(outros);
        if (e.getValor().compareTo(disponivel) > 0) {
            String dotacao = "A dotação " + dot.programaTrabalho() + " · " + dot.naturezaCodigo() + " tem saldo disponível de "
                    + moeda(disponivel.max(BigDecimal.ZERO));
            Liberacao.exigir(Trava.SALDO_DOTACAO, area(e.getOrigem()), dotacao + ": não dá para empenhar "
                    + moeda(e.getValor()) + ". Para reforçar a dotação, cadastre um crédito adicional ou remanejamento "
                    + "em Orçamento > Alterações orçamentárias.",
                    dotacao + " e o empenho é de " + moeda(e.getValor()) + ". A dotação fica excedida em "
                            + moeda(e.getValor().subtract(disponivel)) + ". A Lei 4.320/64 (art. 59) proíbe empenhar além do "
                            + "crédito: o caminho regular é um crédito adicional ou remanejamento.");
        }
    }

    private Empenho.Dados resolver(DadosEmpenho d, Empenho atual) {
        UnidadeGestora ug = unidades.findById(d.unidadeGestoraId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Unidade Gestora não encontrada."));
        boolean mesmaUg = atual != null && atual.getUnidadeGestora().getId().equals(ug.getId());
        if (!mesmaUg && !ug.disponivelEm(UsoModulo.CONTRATOS)) {
            throw new RegraNegocioException("A Unidade Gestora " + ug.getCodigo() + " não está liberada para Contratos.");
        }
        Dotacao dot = orcamento.dotacoesPorId(List.of(d.dotacaoId())).stream().findFirst()
                .orElseThrow(() -> new RecursoNaoEncontradoException("Dotação não encontrada."));
        if (dot.exercicio() != d.ano() || !dot.unidadeGestoraId().equals(ug.getId())) {
            throw new RegraNegocioException("A dotação precisa ser da LOA de " + d.ano() + " e da Unidade Gestora do empenho.");
        }
        Fornecedor f = fornecedores.findById(d.fornecedorId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Fornecedor não encontrado."));
        return new Empenho.Dados(ug, d.ano(), d.numero(), d.dataEmissao(), d.dotacaoId(), f, d.processo(),
                d.notaReserva(), d.meses(), d.observacao());
    }

    private Empenho empenho(Long id) {
        return empenhos.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Empenho não encontrado."));
    }

    // ---------- Nota de lançamento ----------

    public NotaLancamento incluirNota(Long empenhoId, NotaLancamento.Dados d) {
        trava.doEmpenho(empenhoId);
        Empenho e = empenho(empenhoId);
        exigirNumeroNota(e, d, -1L);
        AtesteParaPagar a = atesteDaNota(e.getOrigem(), d);
        NotaLancamento n = new NotaLancamento(e, d);
        exigirNoMes(e, n, null);
        exigirDentroDoAtestado(a, n, null);
        return notas.save(n);
    }

    public NotaLancamento alterarNota(Long id, NotaLancamento.Dados d) {
        trava.daNota(id);
        NotaLancamento n = nota(id);
        exigirSemMovimento(movimentos.findAllByNotaLancamentoId(id), n.getEmpenho().getOrigem(),
                "A nota " + n.numeroFormatado());
        exigirNumeroNota(n.getEmpenho(), d, id);
        AtesteParaPagar a = atesteDaNota(n.getEmpenho().getOrigem(), d);
        exigirMesmaFaturaDosPagamentos(id, a);
        n.alterar(d);
        exigirNoMes(n.getEmpenho(), n, id);
        exigirDentroDoAtestado(a, n, id);
        BigDecimal programado = soma(programacoes.findAllByNotaLancamentoId(id), ProgramacaoDesembolso::getValor);
        if (programado.compareTo(n.getValor()) > 0) {
            throw new RegraNegocioException("A nota já tem " + moeda(programado) + " em programações de desembolso: o valor não pode ficar menor.");
        }
        return n;
    }

    public void excluirNota(Long id) {
        trava.daNota(id);
        NotaLancamento n = nota(id);
        Cadeia cadeia = new Cadeia();
        cadeia.incluir(n);
        cadeia.liberar(n.getEmpenho().getOrigem(), "A nota " + n.numeroFormatado(),
                "A nota tem programação de desembolso: exclua as programações antes ou estorne a nota.");
        cadeia.excluir();
        notas.delete(n);
    }

    private void exigirNumeroNota(Empenho e, NotaLancamento.Dados d, Long excetoId) {
        if (notas.numeroUsado(e.getUnidadeGestora().getId(), (short) d.ano(), d.numero().trim().toUpperCase(), excetoId)) {
            throw new RegraNegocioException("Já existe a nota de lançamento " + d.ano() + "NL" + d.numero().trim().toUpperCase()
                    + " nessa Unidade Gestora.");
        }
    }

    /** O que se liquida num mês não passa do programado no empenho para aquele mês. */
    private void exigirNoMes(Empenho e, NotaLancamento n, Long excetoId) {
        BigDecimal outras = soma(notas.findAllByEmpenhoId(e.getId()).stream()
                .filter(x -> x.getMesReferencia() == n.getMesReferencia() && (excetoId == null || !x.getId().equals(excetoId)))
                .toList(), NotaLancamento::getValor);
        BigDecimal programado = e.programadoNoMes(n.getMesReferencia());
        BigDecimal saldo = programado.subtract(outras);
        if (n.getValor().compareTo(saldo) > 0) {
            throw new RegraNegocioException("Saldo do empenho no mês " + n.getMesReferencia() + ": " + moeda(saldo)
                    + ". A nota de " + moeda(n.getValor()) + " passa do programado.");
        }
    }

    /** Se a regra em vigor na data da nota manda atestar antes de liquidar. */
    public boolean exigeAtesteParaLiquidar(java.time.LocalDate data) {
        return RegraSistema.EXIGE.equals(regras.valor(RegraSistema.DESPESA_ATESTE_ANTES_DA_LIQUIDACAO, data));
    }

    /**
     * Ordem da despesa (Henrique, 25/12/2026): empenho, ateste, liquidação e pagamento. A nota liquida uma fatura
     * atestada do mesmo contrato ou da mesma despesa. O Administrador Geral pode liquidar antes do ateste.
     */
    private AtesteParaPagar atesteDaNota(ProcessoFinanceiro origem, NotaLancamento.Dados d) {
        boolean exige = exigeAtesteParaLiquidar(d.data());
        if (d.atesteId() == null) {
            if (exige) {
                liberarLiquidacao(origem, "Escolha a fatura atestada. A liquidação só é registrada depois do ateste.");
            }
            return null;
        }
        AtesteParaPagar a = ateste(origem, d.atesteId());
        if (exige && !a.atestado()) {
            liberarLiquidacao(origem, "A fatura " + a.numeroDocumento() + " ainda não foi atestada.");
        } else if (exige && d.data().isBefore(a.dataAteste())) {
            liberarLiquidacao(origem, "A nota de lançamento não pode ser anterior ao ateste da fatura ("
                    + a.dataAteste().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) + ").");
        }
        return a;
    }

    private static void liberarLiquidacao(ProcessoFinanceiro origem, String recusa) {
        Liberacao.exigir(Trava.LIQUIDACAO_SEM_ATESTE, area(origem), recusa, recusa + " A despesa fica liquidada sem que "
                + "alguém tenha confirmado a entrega ou o serviço até esse dia.");
    }

    /** O que se liquida de uma fatura não passa do valor atestado (já sem glosas; a multa é descontada no pagamento). */
    private void exigirDentroDoAtestado(AtesteParaPagar a, NotaLancamento n, Long excetoId) {
        if (a == null) {
            return;
        }
        BigDecimal outras = soma(notas.findAllByAtesteId(a.id()).stream()
                .filter(x -> excetoId == null || !x.getId().equals(excetoId)).toList(), NotaLancamento::getValor);
        BigDecimal saldo = a.valorAtestado().subtract(outras).max(BigDecimal.ZERO);
        if (n.getValor().compareTo(saldo) > 0) {
            throw new RegraNegocioException("A fatura " + a.numeroDocumento() + " tem " + moeda(saldo)
                    + " atestados a liquidar. A nota de " + moeda(n.getValor()) + " passa desse saldo.");
        }
    }

    /** A nota não troca de fatura depois que a fatura dela foi paga. */
    private void exigirMesmaFaturaDosPagamentos(Long notaId, AtesteParaPagar a) {
        boolean outra = a != null && programacoes.findAllByNotaLancamentoId(notaId).stream()
                .flatMap(p -> pagamentos.findAllByProgramacaoDesembolsoId(p.getId()).stream())
                .anyMatch(g -> g.getAtesteId() != null && !g.getAtesteId().equals(a.id()));
        if (outra) {
            throw new RegraNegocioException("Esta nota já tem pagamento de outra fatura: a fatura dela não pode mudar.");
        }
    }

    private NotaLancamento nota(Long id) {
        return notas.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Nota de lançamento não encontrada."));
    }

    // ---------- Programação de desembolso ----------

    public ProgramacaoDesembolso incluirProgramacao(Long notaId, ProgramacaoDesembolso.Dados d) {
        trava.daNota(notaId);
        NotaLancamento n = nota(notaId);
        exigirNumeroProgramacao(n, d, -1L);
        ProgramacaoDesembolso p = new ProgramacaoDesembolso(n, d);
        exigirSaldoNota(n, p, null);
        return programacoes.save(p);
    }

    public ProgramacaoDesembolso alterarProgramacao(Long id, ProgramacaoDesembolso.Dados d) {
        trava.daProgramacao(id);
        ProgramacaoDesembolso p = programacao(id);
        exigirSemMovimento(movimentos.findAllByProgramacaoDesembolsoId(id), p.getNotaLancamento().getEmpenho().getOrigem(),
                "A programação " + p.numeroFormatado());
        exigirNumeroProgramacao(p.getNotaLancamento(), d, id);
        p.alterar(d);
        exigirSaldoNota(p.getNotaLancamento(), p, id);
        BigDecimal pago = soma(pagamentos.findAllByProgramacaoDesembolsoId(id), Pagamento::getValorPago);
        if (pago.compareTo(p.getValor()) > 0) {
            throw new RegraNegocioException("A programação já tem " + moeda(pago) + " pagos: o valor não pode ficar menor.");
        }
        return p;
    }

    public void excluirProgramacao(Long id) {
        trava.daProgramacao(id);
        ProgramacaoDesembolso p = programacao(id);
        Cadeia cadeia = new Cadeia();
        cadeia.incluir(p);
        cadeia.liberar(p.getNotaLancamento().getEmpenho().getOrigem(), "A programação " + p.numeroFormatado(),
                "A programação tem pagamento: exclua os pagamentos antes ou cancele a programação.");
        cadeia.excluir();
        programacoes.delete(p);
    }

    private void exigirNumeroProgramacao(NotaLancamento n, ProgramacaoDesembolso.Dados d, Long excetoId) {
        if (programacoes.numeroUsado(n.getEmpenho().getUnidadeGestora().getId(), (short) d.ano(),
                d.numero().trim().toUpperCase(), excetoId)) {
            throw new RegraNegocioException("Já existe a programação de desembolso " + d.ano() + "PD"
                    + d.numero().trim().toUpperCase() + " nessa Unidade Gestora.");
        }
    }

    private void exigirSaldoNota(NotaLancamento n, ProgramacaoDesembolso p, Long excetoId) {
        BigDecimal outras = soma(programacoes.findAllByNotaLancamentoId(n.getId()).stream()
                .filter(x -> excetoId == null || !x.getId().equals(excetoId)).toList(), ProgramacaoDesembolso::getValor);
        BigDecimal saldo = n.getValor().subtract(outras);
        if (p.getValor().compareTo(saldo) > 0) {
            throw new RegraNegocioException("Saldo da nota de lançamento: " + moeda(saldo) + ". A programação de "
                    + moeda(p.getValor()) + " passa desse saldo.");
        }
    }

    private ProgramacaoDesembolso programacao(Long id) {
        return programacoes.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Programação de desembolso não encontrada."));
    }

    // ---------- Pagamento ----------

    public Pagamento incluirPagamento(Long programacaoId, Pagamento.Dados d) {
        trava.daProgramacao(programacaoId);
        ProgramacaoDesembolso p = programacao(programacaoId);
        AtesteParaPagar a = atesteDoPagamento(p, d);
        exigirTipoDocumento(a, d, null);
        Pagamento g = new Pagamento(p, comDocumentoDo(a, d));
        exigirSaldoProgramacao(p, g, null);
        if (a != null) {
            exigirDentroDoAteste(a, g, null);
        }
        return pagamentos.save(g);
    }

    public Pagamento alterarPagamento(Long id, Pagamento.Dados d) {
        trava.doPagamento(id);
        Pagamento g = pagamento(id);
        List<MovimentoExecucao> movs = movimentos.findAllByPagamentoId(id);
        exigirSemMovimento(movs, origem(g.getProgramacaoDesembolso()), "O pagamento " + g.getNumeroDocumento());
        AtesteParaPagar a = atesteDoPagamento(g.getProgramacaoDesembolso(), d);
        exigirTipoDocumento(a, d, g.getTipoDocumento());
        g.alterar(comDocumentoDo(a, d), soma(movs, MovimentoExecucao::getValor));
        exigirSaldoProgramacao(g.getProgramacaoDesembolso(), g, id);
        if (a != null) {
            exigirDentroDoAteste(a, g, id);
        }
        return g;
    }

    public void excluirPagamento(Long id) {
        trava.doPagamento(id);
        Pagamento g = pagamento(id);
        Cadeia cadeia = new Cadeia();
        cadeia.incluir(g);
        cadeia.liberar(origem(g.getProgramacaoDesembolso()), "O pagamento " + g.getNumeroDocumento(), null);
        cadeia.excluir();
        pagamentos.delete(g);
    }

    private static ProcessoFinanceiro origem(ProgramacaoDesembolso p) {
        return p.getNotaLancamento().getEmpenho().getOrigem();
    }

    private static Area area(ProcessoFinanceiro origem) {
        return origem instanceof Contrato ? Area.CONTRATOS : Area.DESPESAS;
    }

    /**
     * Pagamento só de fatura atestada, do mesmo contrato ou da mesma despesa. O Administrador Geral pode pagar antes
     * do ateste: devolve a fatura ainda não atestada, ou null quando ela nem foi cadastrada. Quando a fatura for
     * atestada, o pagamento se liga a ela (FiscalizacaoService).
     */
    private AtesteParaPagar atesteDoPagamento(ProgramacaoDesembolso p, Pagamento.Dados d) {
        // a nota de lançamento já diz qual fatura está sendo paga
        Long daNota = p.getNotaLancamento().getAtesteId();
        if (daNota != null && d.atesteId() != null && !daNota.equals(d.atesteId())) {
            throw new RegraNegocioException("A nota " + p.getNotaLancamento().numeroFormatado()
                    + " liquidou outra fatura. Escolha a fatura dessa nota.");
        }
        Long atesteId = daNota != null ? daNota : d.atesteId();
        if (atesteId == null) {
            return semFaturaEscolhida(p, d);
        }
        ProcessoFinanceiro origem = origem(p);
        AtesteParaPagar a = ateste(origem, atesteId);
        if (!a.atestado()) {
            liberarPagamentoSemAteste(origem, a.numeroDocumento(), "A fatura " + a.numeroDocumento() + " ainda não foi atestada.");
        } else if (d.dataPagamento().isBefore(a.dataAteste())) {
            String recusa = "O pagamento não pode ser anterior ao ateste da fatura ("
                    + a.dataAteste().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) + ").";
            Liberacao.exigir(Trava.PAGAMENTO_SEM_ATESTE, area(origem), recusa, recusa);
        }
        return a;
    }

    /** Fatura do contrato ou da despesa, atestada ou não. */
    private AtesteParaPagar ateste(ProcessoFinanceiro origem, Long id) {
        AtesteParaPagar a = atestes.porId(id).orElseThrow(() -> new RecursoNaoEncontradoException("Ateste não encontrado."));
        boolean contrato = origem instanceof Contrato;
        if (!origem.getId().equals(contrato ? a.contratoId() : a.despesaId())) {
            throw new RegraNegocioException("A fatura escolhida não é " + (contrato ? "deste contrato." : "desta despesa."));
        }
        return a;
    }

    public record RetencaoInformada(Long tributoId, BigDecimal valor) {
    }

    /** Impostos retidos no pagamento, só os que estão em uso na data dele. */
    public List<Pagamento.Retencao> retencoes(List<RetencaoInformada> informadas, java.time.LocalDate dataPagamento) {
        List<Pagamento.Retencao> lista = new ArrayList<>();
        for (RetencaoInformada i : informadas == null ? List.<RetencaoInformada>of() : informadas) {
            TributoRetencao t = tributos.findById(i.tributoId())
                    .orElseThrow(() -> new RecursoNaoEncontradoException("Imposto não encontrado."));
            if (lista.stream().anyMatch(r -> r.getTributo().getId().equals(t.getId()))) {
                throw new RegraNegocioException(t.getNome() + " foi informado duas vezes.");
            }
            if (!t.emUso(dataPagamento)) {
                throw new RegraNegocioException(t.getNome()
                        + " não estava em uso na data do pagamento (Tabelas, Retenção de impostos).");
            }
            lista.add(new Pagamento.Retencao(t, i.valor()));
        }
        return lista;
    }

    /** Se o documento digitado já tem ateste cadastrado, o pagamento fica ligado a ele, para não pagar duas vezes. */
    private AtesteParaPagar semFaturaEscolhida(ProgramacaoDesembolso p, Pagamento.Dados d) {
        ProcessoFinanceiro origem = origem(p);
        String recusa = "Escolha a fatura atestada. O pagamento só é registrado depois do ateste.";
        if (!Liberacao.administradorGeral()) {
            throw new RegraNegocioException(recusa);
        }
        List<AtesteParaPagar> doDono = origem instanceof Contrato ? atestes.doContrato(origem.getId())
                : atestes.daDespesa(origem.getId());
        AtesteParaPagar existente = doDono.stream().filter(a -> a.tipoDocumento().equals(d.tipoDocumento())
                && NumeroDocumento.mesmo(a.numeroDocumento(), d.numeroDocumento())).findFirst().orElse(null);
        if (existente != null && existente.atestado()) {
            throw new RegraNegocioException("A fatura " + existente.numeroDocumento() + " já foi atestada: escolha-a na lista.");
        }
        liberarPagamentoSemAteste(origem, d.numeroDocumento().trim(), recusa);
        return existente;
    }

    private static void liberarPagamentoSemAteste(ProcessoFinanceiro origem, String documento, String recusa) {
        Liberacao.exigir(Trava.PAGAMENTO_SEM_ATESTE, area(origem), recusa,
                "O documento " + documento + " não foi atestado: ninguém confirmou ainda a entrega ou o serviço. "
                        + "O pagamento fica marcado como \"sem ateste\" até a fatura ser atestada.");
    }

    /** Sem fatura, o tipo digitado precisa estar na lista (Tabelas, Listas do sistema) hoje ou na emissão. */
    private void exigirTipoDocumento(AtesteParaPagar a, Pagamento.Dados d, String anterior) {
        if (a == null) {
            listas.exigir(ListaSistema.DOCUMENTO_PAGAMENTO, d.tipoDocumento(), anterior, d.dataEmissao(),
                    "Este tipo de documento não está em uso (Tabelas, Listas do sistema).");
        }
    }

    /** O documento pago é o atestado: tipo, número e emissão vêm do ateste. */
    private static Pagamento.Dados comDocumentoDo(AtesteParaPagar a, Pagamento.Dados d) {
        if (a == null) {
            return d;
        }
        return new Pagamento.Dados(a.id(), a.tipoDocumento(), a.numeroDocumento(),
                a.dataEmissao() != null ? a.dataEmissao() : d.dataEmissao(), d.dataVencimento(), d.dataPagamento(),
                d.parcela(), d.totalParcelas(), d.valorDocumento(), d.desconto(), d.recolhePrevidencia(),
                d.ordemBancaria(), d.observacao(), d.retencoes());
    }

    /** A soma dos pagamentos da fatura não passa do valor a pagar do ateste (já sem glosas e multas). */
    private void exigirDentroDoAteste(AtesteParaPagar a, Pagamento g, Long excetoId) {
        BigDecimal outros = soma(pagamentos.findAllByAtesteId(a.id()).stream()
                .filter(x -> excetoId == null || !x.getId().equals(excetoId)).toList(), Pagamento::getValorPago);
        BigDecimal saldo = a.valorAPagar().subtract(outros).max(BigDecimal.ZERO);
        if (g.getValorPago().compareTo(saldo) > 0) {
            throw new RegraNegocioException("A fatura " + a.numeroDocumento() + " tem " + moeda(saldo)
                    + " liberados pelo ateste. O valor pago de " + moeda(g.getValorPago()) + " passa desse saldo.");
        }
    }

    private void exigirSaldoProgramacao(ProgramacaoDesembolso p, Pagamento g, Long excetoId) {
        BigDecimal outros = soma(pagamentos.findAllByProgramacaoDesembolsoId(p.getId()).stream()
                .filter(x -> excetoId == null || !x.getId().equals(excetoId)).toList(), Pagamento::getValorPago);
        BigDecimal saldo = p.getValor().subtract(outros);
        if (g.getValorPago().compareTo(saldo) > 0) {
            throw new RegraNegocioException("Saldo da programação de desembolso: " + moeda(saldo) + ". O valor pago de "
                    + moeda(g.getValorPago()) + " passa desse saldo.");
        }
    }

    private Pagamento pagamento(Long id) {
        return pagamentos.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Pagamento não encontrado."));
    }

    // ---------- Reforço, anulação e estorno ----------

    /** Depois de um movimento, o documento só muda por outro movimento: o histórico precisa fechar com o valor. */
    private static void exigirSemMovimento(List<MovimentoExecucao> movs, ProcessoFinanceiro origem, String documento) {
        if (!movs.isEmpty()) {
            Liberacao.exigir(Trava.DOCUMENTO_COM_MOVIMENTO, area(origem), recusaComMovimento(documento),
                    documento + " já tem reforço, anulação ou estorno registrado. A alteração muda o valor atual do "
                            + "documento; os movimentos continuam no histórico.");
        }
    }

    private static String recusaComMovimento(String documento) {
        return documento + " já tem reforço, anulação ou estorno registrado e não pode mais ser alterado nem excluído. "
                + "Registre um novo movimento.";
    }

    /**
     * Tudo o que depende de um documento e precisa sair antes dele: notas, programações, pagamentos e movimentos.
     * Só o Administrador Geral exclui em cadeia.
     */
    private class Cadeia {
        private final List<NotaLancamento> nls = new ArrayList<>();
        private final List<ProgramacaoDesembolso> pds = new ArrayList<>();
        private final List<Pagamento> pags = new ArrayList<>();
        private final List<MovimentoExecucao> movs = new ArrayList<>();
        /** Movimentos do próprio documento que se quer excluir. */
        private boolean proprioMovimento;

        void incluir(Empenho e) {
            comecar(movimentos.findAllByEmpenhoId(e.getId()));
            notas.findAllByEmpenhoId(e.getId()).forEach(n -> {
                nls.add(n);
                incluir(n);
            });
        }

        void incluir(NotaLancamento n) {
            comecar(movimentos.findAllByNotaLancamentoId(n.getId()));
            programacoes.findAllByNotaLancamentoId(n.getId()).forEach(p -> {
                pds.add(p);
                incluir(p);
            });
        }

        void incluir(ProgramacaoDesembolso p) {
            comecar(movimentos.findAllByProgramacaoDesembolsoId(p.getId()));
            pagamentos.findAllByProgramacaoDesembolsoId(p.getId()).forEach(g -> {
                pags.add(g);
                incluir(g);
            });
        }

        void incluir(Pagamento g) {
            comecar(movimentos.findAllByPagamentoId(g.getId()));
        }

        /** O primeiro documento incluído é o que se quer excluir; os demais dependem dele. */
        private void comecar(List<MovimentoExecucao> dele) {
            if (nls.isEmpty() && pds.isEmpty() && pags.isEmpty() && movs.isEmpty()) {
                proprioMovimento = !dele.isEmpty();
            }
            movs.addAll(dele);
        }

        void liberar(ProcessoFinanceiro origem, String documento, String recusaComFilhos) {
            List<String> partes = new ArrayList<>();
            contar(partes, nls.size(), "nota de lançamento", "notas de lançamento");
            contar(partes, pds.size(), "programação de desembolso", "programações de desembolso");
            contar(partes, pags.size(), "pagamento", "pagamentos");
            contar(partes, movs.size(), "movimento (reforço, anulação ou estorno)", "movimentos (reforços, anulações ou estornos)");
            if (partes.isEmpty()) {
                return;
            }
            String lista = partes.size() == 1 ? partes.getFirst()
                    : String.join(", ", partes.subList(0, partes.size() - 1)) + " e " + partes.getLast();
            BigDecimal pago = soma(pags, Pagamento::getValorPago);
            Liberacao.exigir(Trava.EXCLUSAO_EM_CADEIA, area(origem),
                    proprioMovimento ? recusaComMovimento(documento) : recusaComFilhos,
                    documento + " será excluído com tudo o que depende dele: ".replace("excluído",
                            documento.startsWith("O ") ? "excluído" : "excluída").replace("dele",
                            documento.startsWith("O ") ? "dele" : "dela") + lista + "."
                            + (pago.signum() > 0 ? " Já foram pagos " + moeda(pago) + "." : "")
                            + " Não dá para desfazer; o que saiu fica descrito na Auditoria.");
        }

        private static void contar(List<String> partes, int n, String um, String varios) {
            if (n > 0) {
                partes.add(n + " " + (n == 1 ? um : varios));
            }
        }

        void excluir() {
            movimentos.deleteAll(movs);
            pagamentos.deleteAll(pags);
            programacoes.deleteAll(pds);
            notas.deleteAll(nls);
        }
    }

    /** Reforço ou anulação do empenho, mês a mês. */
    public MovimentoExecucao movimentarEmpenho(Long id, MovimentoExecucao.Tipo tipo, MovimentoExecucao.Dados d) {
        trava.doEmpenho(id);
        Empenho e = empenho(id);
        orcamento.travarDotacao(e.getDotacaoId());
        MovimentoExecucao m = MovimentoExecucao.doEmpenho(e, tipo, d);
        if (tipo == MovimentoExecucao.Tipo.REFORCO) {
            e.getOrigem().exigirAbertoParaEmpenho();
            if (d.data().getYear() != e.getAno()) {
                throw new RegraNegocioException("O reforço precisa ser do mesmo ano do empenho.");
            }
            e.aplicar(m);
            exigirDentroDoLimite(e.getOrigem(), e, id);
            exigirSaldoNaDotacao(e, id);
        } else {
            exigirSaldoParaAnular(e, m);
            e.aplicar(m);
        }
        return movimentos.save(m);
    }

    /** Só se anula o que ainda não foi liquidado no mês. */
    private void exigirSaldoParaAnular(Empenho e, MovimentoExecucao m) {
        List<NotaLancamento> nls = notas.findAllByEmpenhoId(e.getId());
        m.getMeses().forEach((mes, v) -> {
            BigDecimal liquidado = soma(nls.stream().filter(n -> n.getMesReferencia() == mes).toList(), NotaLancamento::getValor);
            BigDecimal saldo = e.programadoNoMes(mes).subtract(liquidado);
            if (v.compareTo(saldo) > 0) {
                throw new RegraNegocioException("No mês " + mes + " há " + moeda(saldo) + " sem liquidação: não dá para anular "
                        + moeda(v) + "." + (liquidado.signum() > 0 ? " Para anular mais, estorne antes a nota de lançamento." : ""));
            }
        });
    }

    public MovimentoExecucao estornarNota(Long id, MovimentoExecucao.Dados d) {
        trava.daNota(id);
        NotaLancamento n = nota(id);
        MovimentoExecucao m = MovimentoExecucao.daNota(n, d);
        BigDecimal programado = soma(programacoes.findAllByNotaLancamentoId(id), ProgramacaoDesembolso::getValor);
        exigirSaldoParaEstornar(m, n.getValor().subtract(programado), programado,
                "da nota de lançamento sem programação de desembolso", "cancele antes a programação de desembolso");
        n.aplicar(m);
        return movimentos.save(m);
    }

    public MovimentoExecucao cancelarProgramacao(Long id, MovimentoExecucao.Dados d) {
        trava.daProgramacao(id);
        ProgramacaoDesembolso p = programacao(id);
        MovimentoExecucao m = MovimentoExecucao.daProgramacao(p, d);
        BigDecimal pago = soma(pagamentos.findAllByProgramacaoDesembolsoId(id), Pagamento::getValorPago);
        exigirSaldoParaEstornar(m, p.getValor().subtract(pago), pago,
                "da programação de desembolso sem pagamento", "estorne antes o pagamento");
        p.aplicar(m);
        return movimentos.save(m);
    }

    /** O valor volta ao saldo da programação e da fatura atestada. */
    public MovimentoExecucao estornarPagamento(Long id, MovimentoExecucao.Dados d) {
        trava.doPagamento(id);
        Pagamento g = pagamento(id);
        MovimentoExecucao m = MovimentoExecucao.doPagamento(g, d);
        exigirSaldoParaEstornar(m, g.getValorPago(), BigDecimal.ZERO, "do pagamento", "");
        g.aplicar(m);
        return movimentos.save(m);
    }

    private static void exigirSaldoParaEstornar(MovimentoExecucao m, BigDecimal saldo, BigDecimal usado, String de,
                                                String antes) {
        if (m.getValor().compareTo(saldo) > 0) {
            throw new RegraNegocioException("Saldo " + de + ": " + moeda(saldo) + ". O valor de " + moeda(m.getValor())
                    + " passa desse saldo." + (usado.signum() > 0 ? " Para devolver mais, " + antes + "." : ""));
        }
    }
}
