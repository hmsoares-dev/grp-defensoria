package br.gov.sp.defensoria.grp.contratos.api;

import br.gov.sp.defensoria.grp.comum.Versao;
import br.gov.sp.defensoria.grp.contratos.aplicacao.ExecucaoService;
import br.gov.sp.defensoria.grp.contratos.aplicacao.ExecucaoService.DadosEmpenho;
import br.gov.sp.defensoria.grp.contratos.aplicacao.ExecucaoService.Execucao;
import br.gov.sp.defensoria.grp.contratos.aplicacao.ExecucaoService.RetencaoInformada;
import br.gov.sp.defensoria.grp.contratos.dominio.Empenho;
import br.gov.sp.defensoria.grp.contratos.dominio.MovimentoExecucao;
import br.gov.sp.defensoria.grp.contratos.dominio.NotaLancamento;
import br.gov.sp.defensoria.grp.contratos.dominio.Pagamento;
import br.gov.sp.defensoria.grp.contratos.dominio.ProgramacaoDesembolso;
import br.gov.sp.defensoria.grp.contratos.dominio.TipoDocumentoPagamento;
import br.gov.sp.defensoria.grp.contratos.fiscalizacao.AtestesParaPagamento.AtesteParaPagar;
import br.gov.sp.defensoria.grp.orcamento.OrcamentoParaContratos.Dotacao;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Execução financeira do contrato: empenhos, notas de lançamento, programações de desembolso e pagamentos. */
@RestController
@RequestMapping("/api/v1")
class ExecucaoController {

    private final ExecucaoService servico;

    ExecucaoController(ExecucaoService servico) {
        this.servico = servico;
    }

    private static BigDecimal soma(List<BigDecimal> valores) {
        return valores.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static Instant alteradoEm(br.gov.sp.defensoria.grp.comum.EntidadeAuditavel e) {
        return e.getAlteradoEm() != null ? e.getAlteradoEm() : e.getCriadoEm();
    }

    private static String alteradoPor(br.gov.sp.defensoria.grp.comum.EntidadeAuditavel e) {
        return e.getAlteradoPor() != null ? e.getAlteradoPor() : e.getCriadoPor();
    }

    // ---------- Consulta ----------

    record DotacaoDto(Long id, String programaTrabalho, String acao, String natureza, String naturezaDescricao,
                      String fonte, String fonteDescricao, BigDecimal valor, BigDecimal empenhado, BigDecimal saldo) {
        static DotacaoDto de(Dotacao d, BigDecimal empenhado) {
            BigDecimal emp = empenhado == null ? BigDecimal.ZERO : empenhado;
            return new DotacaoDto(d.id(), d.programaTrabalho(), d.acaoDescricao(), d.naturezaCodigo(),
                    d.naturezaDescricao(), d.fonteCodigo(), d.fonteDescricao(), d.valor(), emp, d.valor().subtract(emp));
        }
    }

    record UgRef(Long id, String codigo, String nome) {
    }

    /** Reforço, anulação, estorno ou cancelamento de um documento da execução. */
    record MovimentoDto(Long id, MovimentoExecucao.Tipo tipo, LocalDate data, String numero, BigDecimal valor,
                        Map<Integer, BigDecimal> meses, String motivo, String registradoPor, Instant registradoEm) {
        static MovimentoDto de(MovimentoExecucao m) {
            Map<Integer, BigDecimal> meses = new TreeMap<>();
            m.getMeses().forEach((mes, v) -> meses.put((int) mes, v));
            return new MovimentoDto(m.getId(), m.getTipo(), m.getData(), m.getNumeroMovimento(), m.getValor(), meses,
                    m.getMotivo(), m.getCriadoPor(), m.getCriadoEm());
        }
    }

    private static List<MovimentoDto> movimentosDe(Execucao x, Function<MovimentoExecucao, Long> documento, Long id) {
        return x.movimentos().stream().filter(m -> id.equals(documento.apply(m))).map(MovimentoDto::de).toList();
    }

    record EmpenhoDto(Long id, UgRef unidadeGestora, int ano, String numero, String numeroFormatado,
                      LocalDate dataEmissao, DotacaoDto dotacao, boolean dotacaoExcedida, Long fornecedorId,
                      String fornecedor, String processo, String notaReserva, BigDecimal valor,
                      Map<Integer, BigDecimal> meses, Map<Integer, BigDecimal> liquidadoPorMes, BigDecimal liquidado,
                      BigDecimal pago, String observacao, Instant alteradoEm, String alteradoPor, Versao versao,
                      List<MovimentoDto> movimentos) {
    }

    /** fatura: número do documento atestado. semAteste: a regra pedia o ateste e a nota não tem fatura atestada. */
    record NotaDto(Long id, Long atesteId, String fatura, boolean semAteste, Long empenhoId, String empenho, int ano, String numero, String numeroFormatado,
                   LocalDate data, int mesReferencia, BigDecimal valor, BigDecimal programado, String observacao,
                   Instant alteradoEm, String alteradoPor, Versao versao, List<MovimentoDto> movimentos) {
    }

    /** atesteId: fatura da nota de lançamento, que é a que se paga. */
    record ProgramacaoDto(Long id, Long atesteId, Long notaLancamentoId, String notaLancamento, String empenho, int ano,
                          String numero, String numeroFormatado, LocalDate data, BigDecimal valor, BigDecimal pago,
                          String observacao, Instant alteradoEm, String alteradoPor, Versao versao,
                          List<MovimentoDto> movimentos) {
    }

    /** Fatura para pagamento: atestada (com o saldo liberado) ou ainda aguardando ateste. */
    record FaturaDto(Long atesteId, boolean atestada, LocalDate competencia, TipoDocumentoPagamento tipoDocumento,
                     String numeroDocumento, LocalDate dataEmissao, LocalDate dataAteste, BigDecimal valorDocumento,
                     BigDecimal valorAtestado, BigDecimal liquidado, BigDecimal saldoALiquidar,
                     BigDecimal valorAPagar, BigDecimal pago, BigDecimal saldo) {
    }

    record RetencaoDto(Long tributoId, String nome, BigDecimal aliquota, BigDecimal base, BigDecimal valor) {
    }

    /** retencoes e valorRetido: vigentes, já sem a parte estornada. valorLiquido: o que o fornecedor recebe. */
    record PagamentoDto(Long id, Long atesteId, Long programacaoDesembolsoId, String programacaoDesembolso, String empenho,
                        TipoDocumentoPagamento tipoDocumento, String numeroDocumento, LocalDate dataEmissao,
                        LocalDate dataVencimento, LocalDate dataPagamento, Integer parcela, Integer totalParcelas,
                        BigDecimal valorDocumento, BigDecimal desconto, BigDecimal valorPago,
                        List<RetencaoDto> retencoes, BigDecimal valorRetido, BigDecimal valorLiquido,
                        boolean recolhePrevidencia, String ordemBancaria, String observacao, Instant alteradoEm,
                        String alteradoPor, Versao versao, List<MovimentoDto> movimentos) {
    }

    /** Resumo: do valor atualizado do contrato até o que foi pago. Sem contrato, valorAtual e saldoAEmpenhar vêm nulos. */
    record ResumoDto(BigDecimal valorAtual, BigDecimal empenhado, BigDecimal liquidado, BigDecimal programado,
                     BigDecimal pago, BigDecimal retido, BigDecimal saldoAEmpenhar, BigDecimal aLiquidar, BigDecimal aPagar) {
    }

    record ExecucaoDto(ResumoDto resumo, List<EmpenhoDto> empenhos, List<NotaDto> notas,
                       List<ProgramacaoDto> programacoes, List<PagamentoDto> pagamentos,
                       List<FaturaDto> faturas) {
    }

    @GetMapping("/contratos/{id}/execucao")
    @Transactional(readOnly = true)
    ExecucaoDto execucao(@PathVariable Long id) {
        return dto(servico.execucao(id));
    }

    @GetMapping("/despesas-sem-contrato/{id}/execucao")
    @Transactional(readOnly = true)
    ExecucaoDto execucaoDespesa(@PathVariable Long id) {
        return dto(servico.execucaoDespesa(id));
    }

    private ExecucaoDto dto(Execucao x) {
        Map<Long, List<NotaLancamento>> notasPorEmpenho = x.notas().stream()
                .collect(Collectors.groupingBy(n -> n.getEmpenho().getId()));
        Map<Long, List<ProgramacaoDesembolso>> pdsPorNota = x.programacoes().stream()
                .collect(Collectors.groupingBy(p -> p.getNotaLancamento().getId()));
        Map<Long, List<Pagamento>> pagsPorPd = x.pagamentos().stream()
                .collect(Collectors.groupingBy(g -> g.getProgramacaoDesembolso().getId()));
        Function<Long, BigDecimal> pagoNoPd = pd -> soma(pagsPorPd.getOrDefault(pd, List.of()).stream()
                .map(Pagamento::getValorPago).toList());

        List<EmpenhoDto> empenhos = x.empenhos().stream().map(e -> {
            List<NotaLancamento> nls = notasPorEmpenho.getOrDefault(e.getId(), List.of());
            Map<Integer, BigDecimal> porMes = new TreeMap<>();
            nls.forEach(n -> porMes.merge((int) n.getMesReferencia(), n.getValor(), BigDecimal::add));
            BigDecimal pago = soma(nls.stream().flatMap(n -> pdsPorNota.getOrDefault(n.getId(), List.of()).stream())
                    .map(p -> pagoNoPd.apply(p.getId())).toList());
            Dotacao d = x.dotacoes().get(e.getDotacaoId());
            DotacaoDto dot = d == null ? null : DotacaoDto.de(d, x.empenhadoPorDotacao().get(d.id()));
            Map<Integer, BigDecimal> meses = new TreeMap<>();
            e.getMeses().forEach((m, v) -> meses.put((int) m, v));
            var ug = e.getUnidadeGestora();
            return new EmpenhoDto(e.getId(), new UgRef(ug.getId(), ug.getCodigo(), ug.getNome()), e.getAno(),
                    e.getNumero(), e.numeroFormatado(), e.getDataEmissao(), dot, dot != null && dot.saldo().signum() < 0,
                    e.getFornecedor().getId(), e.getFornecedor().getNome(), e.getProcesso(), e.getNotaReserva(),
                    e.getValor(), meses, porMes, soma(nls.stream().map(NotaLancamento::getValor).toList()), pago,
                    e.getObservacao(), alteradoEm(e), alteradoPor(e), Versao.de(e),
                    movimentosDe(x, MovimentoExecucao::getEmpenhoId, e.getId()));
        }).toList();

        Map<Long, AtesteParaPagar> faturaDe = x.atestes().stream().collect(Collectors.toMap(AtesteParaPagar::id, Function.identity()));
        List<NotaDto> notas = x.notas().stream().map(n -> new NotaDto(n.getId(), n.getAtesteId(),
                n.getAtesteId() == null || !faturaDe.containsKey(n.getAtesteId()) ? null : faturaDe.get(n.getAtesteId()).numeroDocumento(),
                (n.getAtesteId() == null || !faturaDe.get(n.getAtesteId()).atestado()) && servico.exigeAtesteParaLiquidar(n.getData()),
                n.getEmpenho().getId(),
                n.getEmpenho().numeroFormatado(), n.getAno(), n.getNumero(), n.numeroFormatado(), n.getData(),
                n.getMesReferencia(), n.getValor(),
                soma(pdsPorNota.getOrDefault(n.getId(), List.of()).stream().map(ProgramacaoDesembolso::getValor).toList()),
                n.getObservacao(), alteradoEm(n), alteradoPor(n), Versao.de(n),
                movimentosDe(x, MovimentoExecucao::getNotaLancamentoId, n.getId()))).toList();

        List<ProgramacaoDto> pds = x.programacoes().stream().map(p -> new ProgramacaoDto(p.getId(), p.getNotaLancamento().getAtesteId(),
                p.getNotaLancamento().getId(), p.getNotaLancamento().numeroFormatado(),
                p.getNotaLancamento().getEmpenho().numeroFormatado(), p.getAno(), p.getNumero(), p.numeroFormatado(),
                p.getData(), p.getValor(), pagoNoPd.apply(p.getId()), p.getObservacao(), alteradoEm(p),
                alteradoPor(p), Versao.de(p), movimentosDe(x, MovimentoExecucao::getProgramacaoDesembolsoId, p.getId()))).toList();

        List<PagamentoDto> pags = x.pagamentos().stream().map(g -> {
            var p = g.getProgramacaoDesembolso();
            return new PagamentoDto(g.getId(), g.getAtesteId(), p.getId(), p.numeroFormatado(),
                    p.getNotaLancamento().getEmpenho().numeroFormatado(), g.getTipoDocumento(), g.getNumeroDocumento(),
                    g.getDataEmissao(), g.getDataVencimento(), g.getDataPagamento(),
                    g.getParcela() == null ? null : g.getParcela().intValue(),
                    g.getTotalParcelas() == null ? null : g.getTotalParcelas().intValue(), g.getValorDocumento(),
                    g.getDesconto(), g.getValorPago(),
                    g.getRetencoes().stream().map(r -> new RetencaoDto(r.getTributo().getId(), r.getTributo().getNome(),
                            r.getAliquota(), r.getBase(), g.vigente(r))).toList(), g.valorRetido(), g.valorLiquido(), g.isRecolhePrevidencia(), g.getOrdemBancaria(),
                    g.getObservacao(), alteradoEm(g), alteradoPor(g), Versao.de(g),
                    movimentosDe(x, MovimentoExecucao::getPagamentoId, g.getId()));
        }).toList();

        BigDecimal valorAtual = x.limite();
        BigDecimal empenhado = soma(empenhos.stream().map(EmpenhoDto::valor).toList());
        BigDecimal liquidado = soma(notas.stream().map(NotaDto::valor).toList());
        BigDecimal programado = soma(pds.stream().map(ProgramacaoDto::valor).toList());
        BigDecimal pago = soma(pags.stream().map(PagamentoDto::valorPago).toList());
        var resumo = new ResumoDto(valorAtual, empenhado, liquidado, programado, pago,
                soma(pags.stream().map(PagamentoDto::valorRetido).toList()),
                valorAtual == null ? null : valorAtual.subtract(empenhado),
                empenhado.subtract(liquidado), liquidado.subtract(pago));
        List<FaturaDto> faturas = x.atestes().stream().map(a -> {
            BigDecimal pagoNaFatura = soma(x.pagamentos().stream().filter(g -> a.id().equals(g.getAtesteId()))
                    .map(Pagamento::getValorPago).toList());
            BigDecimal liquidadoNaFatura = soma(x.notas().stream().filter(n -> a.id().equals(n.getAtesteId()))
                    .map(NotaLancamento::getValor).toList());
            return new FaturaDto(a.id(), a.atestado(), a.competencia(), a.tipoDocumento(), a.numeroDocumento(),
                    a.dataEmissao(), a.dataAteste(), a.valorDocumento(), a.valorAtestado(), liquidadoNaFatura,
                    a.valorAtestado().subtract(liquidadoNaFatura).max(BigDecimal.ZERO), a.valorAPagar(), pagoNaFatura,
                    a.valorAPagar().subtract(pagoNaFatura).max(BigDecimal.ZERO));
        }).toList();
        return new ExecucaoDto(resumo, empenhos, notas, pds, pags, faturas);
    }

    @GetMapping({"/contratos/{id}/dotacoes", "/despesas-sem-contrato/{id}/dotacoes"})
    @Transactional(readOnly = true)
    List<DotacaoDto> dotacoes(@PathVariable Long id, @RequestParam int ano, @RequestParam Long unidadeGestoraId) {
        return servico.dotacoesParaEmpenho(ano, unidadeGestoraId).stream()
                .map(d -> DotacaoDto.de(d.dotacao(), d.empenhado()))
                .sorted(Comparator.comparing(DotacaoDto::programaTrabalho).thenComparing(DotacaoDto::natureza))
                .toList();
    }

    // ---------- Empenho ----------

    record EmpenhoRequest(
            @NotNull(message = "Informe a Unidade Gestora") Long unidadeGestoraId,
            @NotNull(message = "Informe o ano") @Min(value = 2000, message = "Ano inválido")
            @Max(value = 2100, message = "Ano inválido") Integer ano,
            @NotBlank(message = "Informe o número") @Size(max = 20, message = "No máximo 20 caracteres") String numero,
            @NotNull(message = "Informe a data de emissão") LocalDate dataEmissao,
            @NotNull(message = "Informe a dotação") Long dotacaoId,
            @NotNull(message = "Informe o fornecedor") Long fornecedorId,
            @Size(max = 30, message = "No máximo 30 caracteres") String processo,
            @Size(max = 30, message = "No máximo 30 caracteres") String notaReserva,
            @NotEmpty(message = "Informe a programação mensal") Map<Integer, BigDecimal> meses,
            @Size(max = 2000, message = "No máximo 2000 caracteres") String observacao) {

        DadosEmpenho dados() {
            return new DadosEmpenho(unidadeGestoraId, ano, numero, dataEmissao, dotacaoId, fornecedorId, processo,
                    notaReserva, meses, observacao);
        }
    }

    record IdDto(Long id) {
    }

    @PostMapping("/contratos/{id}/empenhos")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    IdDto incluirEmpenho(@PathVariable Long id, @Valid @RequestBody EmpenhoRequest r) {
        return new IdDto(servico.incluirEmpenho(id, r.dados()).getId());
    }

    @PostMapping("/despesas-sem-contrato/{id}/empenhos")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    IdDto incluirEmpenhoDespesa(@PathVariable Long id, @Valid @RequestBody EmpenhoRequest r) {
        return new IdDto(servico.incluirEmpenhoDespesa(id, r.dados()).getId());
    }

    @PutMapping("/empenhos/{id}")
    @Transactional
    IdDto alterarEmpenho(@PathVariable Long id, @Valid @RequestBody EmpenhoRequest r) {
        return new IdDto(servico.alterarEmpenho(id, r.dados()).getId());
    }

    @DeleteMapping("/empenhos/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void excluirEmpenho(@PathVariable Long id) {
        servico.excluirEmpenho(id);
    }

    // ---------- Nota de lançamento ----------

    record NotaRequest(
            @NotNull(message = "Informe o ano") @Min(value = 2000, message = "Ano inválido")
            @Max(value = 2100, message = "Ano inválido") Integer ano,
            @NotBlank(message = "Informe o número") @Size(max = 20, message = "No máximo 20 caracteres") String numero,
            @NotNull(message = "Informe a data") LocalDate data,
            @NotNull(message = "Informe o mês de referência") @Min(value = 1, message = "Mês inválido")
            @Max(value = 12, message = "Mês inválido") Integer mesReferencia,
            @NotNull(message = "Informe o valor") @DecimalMin(value = "0.01", message = "O valor precisa ser maior que zero")
            @Digits(integer = 13, fraction = 2, message = "Valor com no máximo 2 casas decimais") BigDecimal valor,
            @Size(max = 2000, message = "No máximo 2000 caracteres") String observacao,
            Long atesteId) {

        NotaLancamento.Dados dados() {
            return new NotaLancamento.Dados(ano, numero, data, mesReferencia, valor, observacao, atesteId);
        }
    }

    @PostMapping("/empenhos/{id}/notas-lancamento")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    IdDto incluirNota(@PathVariable Long id, @Valid @RequestBody NotaRequest r) {
        return new IdDto(servico.incluirNota(id, r.dados()).getId());
    }

    @PutMapping("/notas-lancamento/{id}")
    @Transactional
    IdDto alterarNota(@PathVariable Long id, @Valid @RequestBody NotaRequest r) {
        return new IdDto(servico.alterarNota(id, r.dados()).getId());
    }

    @DeleteMapping("/notas-lancamento/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void excluirNota(@PathVariable Long id) {
        servico.excluirNota(id);
    }

    // ---------- Programação de desembolso ----------

    record ProgramacaoRequest(
            @NotNull(message = "Informe o ano") @Min(value = 2000, message = "Ano inválido")
            @Max(value = 2100, message = "Ano inválido") Integer ano,
            @NotBlank(message = "Informe o número") @Size(max = 20, message = "No máximo 20 caracteres") String numero,
            @NotNull(message = "Informe a data") LocalDate data,
            @NotNull(message = "Informe o valor") @DecimalMin(value = "0.01", message = "O valor precisa ser maior que zero")
            @Digits(integer = 13, fraction = 2, message = "Valor com no máximo 2 casas decimais") BigDecimal valor,
            @Size(max = 2000, message = "No máximo 2000 caracteres") String observacao) {

        ProgramacaoDesembolso.Dados dados() {
            return new ProgramacaoDesembolso.Dados(ano, numero, data, valor, observacao);
        }
    }

    @PostMapping("/notas-lancamento/{id}/programacoes-desembolso")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    IdDto incluirProgramacao(@PathVariable Long id, @Valid @RequestBody ProgramacaoRequest r) {
        return new IdDto(servico.incluirProgramacao(id, r.dados()).getId());
    }

    @PutMapping("/programacoes-desembolso/{id}")
    @Transactional
    IdDto alterarProgramacao(@PathVariable Long id, @Valid @RequestBody ProgramacaoRequest r) {
        return new IdDto(servico.alterarProgramacao(id, r.dados()).getId());
    }

    @DeleteMapping("/programacoes-desembolso/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void excluirProgramacao(@PathVariable Long id) {
        servico.excluirProgramacao(id);
    }

    // ---------- Pagamento ----------

    record RetencaoRequest(
            @NotNull(message = "Escolha o imposto") Long tributoId,
            @DecimalMin(value = "0", message = "Alíquota inválida") @DecimalMax(value = "100", message = "Alíquota inválida")
            @Digits(integer = 3, fraction = 4, message = "Alíquota com no máximo 4 casas decimais") BigDecimal aliquota,
            @DecimalMin(value = "0.01", message = "A base de cálculo precisa ser maior que zero")
            @Digits(integer = 13, fraction = 2, message = "Valor com no máximo 2 casas decimais") BigDecimal base) {
    }

    record PagamentoRequest(
            Long atesteId,
            @NotNull(message = "Informe o tipo do documento") TipoDocumentoPagamento tipoDocumento,
            @NotBlank(message = "Informe o número do documento")
            @Size(max = 30, message = "No máximo 30 caracteres") String numeroDocumento,
            LocalDate dataEmissao,
            LocalDate dataVencimento,
            @NotNull(message = "Informe a data do pagamento") LocalDate dataPagamento,
            @Min(value = 1, message = "Parcela inválida") @Max(value = 999, message = "Parcela inválida") Integer parcela,
            @Min(value = 1, message = "Total inválido") @Max(value = 999, message = "Total inválido") Integer totalParcelas,
            @NotNull(message = "Informe o valor do documento")
            @DecimalMin(value = "0.01", message = "O valor precisa ser maior que zero")
            @Digits(integer = 13, fraction = 2, message = "Valor com no máximo 2 casas decimais") BigDecimal valorDocumento,
            @DecimalMin(value = "0.00", message = "O desconto não pode ser negativo")
            @Digits(integer = 13, fraction = 2, message = "Valor com no máximo 2 casas decimais") BigDecimal desconto,
            Boolean recolhePrevidencia,
            @Size(max = 20, message = "No máximo 20 caracteres") String ordemBancaria,
            @Size(max = 2000, message = "No máximo 2000 caracteres") String observacao,
            @Valid List<RetencaoRequest> retencoes) {

        Pagamento.Dados dados(ExecucaoService servico) {
            var impostos = servico.retencoes(retencoes == null ? List.of() : retencoes.stream()
                    .map(x -> new RetencaoInformada(x.tributoId(), x.aliquota(), x.base())).toList(), dataPagamento, valorDocumento);
            return new Pagamento.Dados(atesteId, tipoDocumento, numeroDocumento, dataEmissao, dataVencimento, dataPagamento,
                    parcela, totalParcelas, valorDocumento, desconto, Boolean.TRUE.equals(recolhePrevidencia),
                    ordemBancaria, observacao, impostos);
        }
    }

    @PostMapping("/programacoes-desembolso/{id}/pagamentos")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    IdDto incluirPagamento(@PathVariable Long id, @Valid @RequestBody PagamentoRequest r) {
        return new IdDto(servico.incluirPagamento(id, r.dados(servico)).getId());
    }

    @PutMapping("/pagamentos/{id}")
    @Transactional
    IdDto alterarPagamento(@PathVariable Long id, @Valid @RequestBody PagamentoRequest r) {
        return new IdDto(servico.alterarPagamento(id, r.dados(servico)).getId());
    }

    @DeleteMapping("/pagamentos/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void excluirPagamento(@PathVariable Long id) {
        servico.excluirPagamento(id);
    }

    // ---------- Reforço, anulação e estorno ----------

    /** meses: só no empenho (o valor é a soma deles). valor: nos demais documentos. */
    record MovimentoRequest(
            @Size(max = 30, message = "No máximo 30 caracteres") String numero,
            @NotNull(message = "Informe a data") LocalDate data,
            @DecimalMin(value = "0.01", message = "O valor precisa ser maior que zero")
            @Digits(integer = 13, fraction = 2, message = "Valor com no máximo 2 casas decimais") BigDecimal valor,
            Map<Integer, @Digits(integer = 13, fraction = 2, message = "Valor com no máximo 2 casas decimais") BigDecimal> meses,
            @NotBlank(message = "Informe o motivo") @Size(max = 1000, message = "No máximo 1000 caracteres") String motivo) {

        MovimentoExecucao.Dados dados() {
            return new MovimentoExecucao.Dados(numero, data, valor, meses, motivo);
        }
    }

    @PostMapping("/empenhos/{id}/reforco")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    IdDto reforcarEmpenho(@PathVariable Long id, @Valid @RequestBody MovimentoRequest r) {
        return new IdDto(servico.movimentarEmpenho(id, MovimentoExecucao.Tipo.REFORCO, r.dados()).getId());
    }

    @PostMapping("/empenhos/{id}/anulacao")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    IdDto anularEmpenho(@PathVariable Long id, @Valid @RequestBody MovimentoRequest r) {
        return new IdDto(servico.movimentarEmpenho(id, MovimentoExecucao.Tipo.ANULACAO, r.dados()).getId());
    }

    @PostMapping("/notas-lancamento/{id}/estorno")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    IdDto estornarNota(@PathVariable Long id, @Valid @RequestBody MovimentoRequest r) {
        return new IdDto(servico.estornarNota(id, r.dados()).getId());
    }

    @PostMapping("/programacoes-desembolso/{id}/cancelamento")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    IdDto cancelarProgramacao(@PathVariable Long id, @Valid @RequestBody MovimentoRequest r) {
        return new IdDto(servico.cancelarProgramacao(id, r.dados()).getId());
    }

    @PostMapping("/pagamentos/{id}/estorno")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    IdDto estornarPagamento(@PathVariable Long id, @Valid @RequestBody MovimentoRequest r) {
        return new IdDto(servico.estornarPagamento(id, r.dados()).getId());
    }
}
