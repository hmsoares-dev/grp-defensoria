package br.gov.sp.defensoria.grp.contratos.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.TreeMap;

/**
 * Reforço, anulação ou estorno de um documento da execução financeira. O documento original fica como está
 * no histórico; só o valor vigente dele muda. O movimento não se altera nem se exclui: um engano se desfaz
 * com outro lançamento.
 */
@Entity
@Table(schema = "contratos", name = "movimento_execucao")
public class MovimentoExecucao extends EntidadeAuditavel {

    /** REFORCO e ANULACAO: empenho. ESTORNO: nota de lançamento ou pagamento. CANCELAMENTO: programação. */
    public enum Tipo { REFORCO, ANULACAO, ESTORNO, CANCELAMENTO }

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "contrato_id", updatable = false)
    private Contrato contrato;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "despesa_id", updatable = false)
    private DespesaSemContrato despesa;

    @Column(name = "empenho_id", updatable = false)
    private Long empenhoId;

    @Column(name = "nota_lancamento_id", updatable = false)
    private Long notaLancamentoId;

    @Column(name = "programacao_desembolso_id", updatable = false)
    private Long programacaoDesembolsoId;

    @Column(name = "pagamento_id", updatable = false)
    private Long pagamentoId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    private Tipo tipo;

    /** Documento atingido, como aparece nas telas (2026NE00012). */
    @Column(name = "numero_documento", nullable = false, updatable = false, length = 60)
    private String numeroDocumento;

    /** Número do próprio movimento, quando houver (nota de reforço, guia de devolução). */
    @Column(name = "numero_movimento", updatable = false, length = 30)
    private String numeroMovimento;

    @Column(name = "data_movimento", nullable = false, updatable = false)
    private LocalDate data;

    @Column(nullable = false, updatable = false, precision = 15, scale = 2)
    private BigDecimal valor;

    @Column(nullable = false, updatable = false, length = 1000)
    private String motivo;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(schema = "contratos", name = "movimento_execucao_mes", joinColumns = @JoinColumn(name = "movimento_id"))
    @MapKeyColumn(name = "mes")
    @Column(name = "valor", nullable = false, precision = 15, scale = 2)
    private Map<Short, BigDecimal> meses = new TreeMap<>();

    /** valor é ignorado no empenho (vale a soma dos meses) e obrigatório nos demais. */
    public record Dados(String numero, LocalDate data, BigDecimal valor, Map<Integer, BigDecimal> meses, String motivo) {
    }

    protected MovimentoExecucao() {
    }

    private MovimentoExecucao(ProcessoFinanceiro origem, Tipo tipo, String numeroDocumento, LocalDate dataDocumento, Dados d) {
        switch (origem) {
            case Contrato c -> this.contrato = c;
            case DespesaSemContrato ds -> this.despesa = ds;
            default -> throw new IllegalArgumentException("Origem de movimento desconhecida");
        }
        if (d.data().isBefore(dataDocumento)) {
            throw new RegraNegocioException("A data não pode ser anterior à do documento ("
                    + dataDocumento.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) + ").");
        }
        this.tipo = tipo;
        this.numeroDocumento = numeroDocumento;
        this.numeroMovimento = Fornecedor.vazioComoNulo(d.numero());
        this.data = d.data();
        this.motivo = d.motivo().trim();
    }

    public static MovimentoExecucao doEmpenho(Empenho e, Tipo tipo, Dados d) {
        if (tipo != Tipo.REFORCO && tipo != Tipo.ANULACAO) {
            throw new IllegalArgumentException("Movimento de empenho é reforço ou anulação");
        }
        MovimentoExecucao m = new MovimentoExecucao(e.getOrigem(), tipo, e.numeroFormatado(), e.getDataEmissao(), d);
        m.empenhoId = e.getId();
        m.meses.putAll(Empenho.validarMeses(d.meses() == null ? Map.of() : d.meses()));
        m.valor = m.meses.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return m;
    }

    public static MovimentoExecucao daNota(NotaLancamento n, Dados d) {
        MovimentoExecucao m = new MovimentoExecucao(n.getEmpenho().getOrigem(), Tipo.ESTORNO, n.numeroFormatado(), n.getData(), d);
        m.notaLancamentoId = n.getId();
        m.valor = valorInformado(d);
        return m;
    }

    public static MovimentoExecucao daProgramacao(ProgramacaoDesembolso p, Dados d) {
        MovimentoExecucao m = new MovimentoExecucao(p.getNotaLancamento().getEmpenho().getOrigem(), Tipo.CANCELAMENTO,
                p.numeroFormatado(), p.getData(), d);
        m.programacaoDesembolsoId = p.getId();
        m.valor = valorInformado(d);
        return m;
    }

    public static MovimentoExecucao doPagamento(Pagamento g, Dados d) {
        ProgramacaoDesembolso p = g.getProgramacaoDesembolso();
        MovimentoExecucao m = new MovimentoExecucao(p.getNotaLancamento().getEmpenho().getOrigem(), Tipo.ESTORNO,
                g.getNumeroDocumento() + " (" + p.numeroFormatado() + ")", g.getDataPagamento(), d);
        m.pagamentoId = g.getId();
        m.valor = valorInformado(d);
        return m;
    }

    private static BigDecimal valorInformado(Dados d) {
        if (d.valor() == null || d.valor().signum() <= 0) {
            throw new RegraNegocioException("Informe o valor.");
        }
        return d.valor();
    }

    public Long getEmpenhoId() { return empenhoId; }
    public Long getNotaLancamentoId() { return notaLancamentoId; }
    public Long getProgramacaoDesembolsoId() { return programacaoDesembolsoId; }
    public Long getPagamentoId() { return pagamentoId; }
    public Tipo getTipo() { return tipo; }
    public String getNumeroDocumento() { return numeroDocumento; }
    public String getNumeroMovimento() { return numeroMovimento; }
    public LocalDate getData() { return data; }
    public BigDecimal getValor() { return valor; }
    public String getMotivo() { return motivo; }
    public Map<Short, BigDecimal> getMeses() { return meses; }
}
