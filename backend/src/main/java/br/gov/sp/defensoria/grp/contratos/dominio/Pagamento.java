package br.gov.sp.defensoria.grp.contratos.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Pagamento de um documento (nota fiscal, fatura) por uma programação de desembolso. */
@Entity
@Table(schema = "contratos", name = "pagamento")
public class Pagamento extends EntidadeAuditavel {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "programacao_desembolso_id", updatable = false)
    private ProgramacaoDesembolso programacaoDesembolso;

    /**
     * Imposto retido: sai do valor pago e fica com a Defensoria para recolher. Guarda a alíquota usada, para que uma
     * mudança em Tabelas não altere o que já foi pago.
     */
    @Embeddable
    public static class Retencao {

        @ManyToOne(fetch = FetchType.LAZY, optional = false)
        @JoinColumn(name = "tributo_id")
        private TributoRetencao tributo;

        @Column(nullable = false, precision = 7, scale = 4)
        private BigDecimal aliquota;

        @Column(name = "base_calculo", nullable = false, precision = 15, scale = 2)
        private BigDecimal base;

        @Column(nullable = false, precision = 15, scale = 2)
        private BigDecimal valor;

        protected Retencao() {
        }

        public Retencao(TributoRetencao tributo, BigDecimal aliquota, BigDecimal base) {
            this.tributo = tributo;
            this.aliquota = aliquota;
            this.base = base;
            this.valor = base.multiply(aliquota).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        }

        public TributoRetencao getTributo() { return tributo; }
        public BigDecimal getAliquota() { return aliquota; }
        public BigDecimal getBase() { return base; }
        public BigDecimal getValor() { return valor; }
    }

    /** Ateste da fatura paga. Vazio nos pagamentos anteriores à V40 e nos liberados pelo Administrador Geral. */
    @Column(name = "ateste_id")
    private Long atesteId;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_documento", nullable = false, length = 20)
    private TipoDocumentoPagamento tipoDocumento;

    @Column(name = "numero_documento", nullable = false, length = 30)
    private String numeroDocumento;

    @Column(name = "data_emissao")
    private LocalDate dataEmissao;

    @Column(name = "data_vencimento")
    private LocalDate dataVencimento;

    @Column(name = "data_pagamento", nullable = false)
    private LocalDate dataPagamento;

    private Short parcela;

    @Column(name = "total_parcelas")
    private Short totalParcelas;

    @Column(name = "valor_documento", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorDocumento;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal desconto;

    @Column(name = "valor_pago", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorPago;

    @Column(name = "recolhe_previdencia", nullable = false)
    private boolean recolhePrevidencia;

    @Column(name = "ordem_bancaria", length = 20)
    private String ordemBancaria;

    @Column(length = 2000)
    private String observacao;

    @ElementCollection
    @CollectionTable(schema = "contratos", name = "retencao_pagamento", joinColumns = @JoinColumn(name = "pagamento_id"))
    private List<Retencao> retencoes = new ArrayList<>();

    public record Dados(Long atesteId, TipoDocumentoPagamento tipoDocumento, String numeroDocumento, LocalDate dataEmissao,
                        LocalDate dataVencimento, LocalDate dataPagamento, Integer parcela, Integer totalParcelas,
                        BigDecimal valorDocumento, BigDecimal desconto, boolean recolhePrevidencia,
                        String ordemBancaria, String observacao, List<Retencao> retencoes) {
    }

    protected Pagamento() {
    }

    public Pagamento(ProgramacaoDesembolso pd, Dados d) {
        this.programacaoDesembolso = pd;
        definir(d, BigDecimal.ZERO);
    }

    /** @param estornado total já estornado deste pagamento, que continua fora do valor pago */
    public void alterar(Dados d, BigDecimal estornado) {
        definir(d, estornado);
    }

    /** Liga o pagamento à fatura atestada depois, ou desliga (null) quando o ateste é excluído. */
    public void ligarAteste(Long atesteId) {
        this.atesteId = atesteId;
    }

    /** Estorno, no todo ou em parte: diminui o valor vigente. */
    public void aplicar(MovimentoExecucao m) {
        this.valorPago = valorPago.subtract(m.getValor());
    }

    private void definir(Dados d, BigDecimal estornado) {
        BigDecimal desc = d.desconto() == null ? BigDecimal.ZERO : d.desconto();
        if (desc.compareTo(d.valorDocumento()) >= 0) {
            throw new RegraNegocioException("O desconto precisa ser menor que o valor do documento.");
        }
        BigDecimal vigente = d.valorDocumento().subtract(desc).subtract(estornado);
        if (vigente.signum() < 0) {
            throw new RegraNegocioException("Este pagamento já teve estorno maior que o novo valor.");
        }
        if ((d.parcela() == null) != (d.totalParcelas() == null)) {
            throw new RegraNegocioException("Informe a parcela e o total de parcelas (ou nenhum dos dois).");
        }
        if (d.parcela() != null && d.parcela() > d.totalParcelas()) {
            throw new RegraNegocioException("A parcela não pode ser maior que o total de parcelas.");
        }
        if (d.dataEmissao() != null && d.dataPagamento().isBefore(d.dataEmissao())) {
            throw new RegraNegocioException("O pagamento não pode ser anterior à emissão do documento.");
        }
        if (d.dataPagamento().isBefore(programacaoDesembolso.getData())) {
            throw new RegraNegocioException("O pagamento não pode ser anterior à programação de desembolso.");
        }
        BigDecimal retido = BigDecimal.ZERO;
        for (Retencao r : d.retencoes()) {
            if (r.getBase().compareTo(d.valorDocumento()) > 0) {
                throw new RegraNegocioException("A base de cálculo de " + r.getTributo().getNome()
                        + " não pode passar do valor do documento.");
            }
            retido = retido.add(r.getValor());
        }
        if (retido.signum() > 0 && retido.compareTo(d.valorDocumento().subtract(desc)) >= 0) {
            throw new RegraNegocioException("Os impostos retidos precisam ser menores que o valor a pagar.");
        }
        this.retencoes.clear();
        this.retencoes.addAll(d.retencoes());
        this.atesteId = d.atesteId();
        this.tipoDocumento = d.tipoDocumento();
        this.numeroDocumento = d.numeroDocumento().trim();
        this.dataEmissao = d.dataEmissao();
        this.dataVencimento = d.dataVencimento();
        this.dataPagamento = d.dataPagamento();
        this.parcela = d.parcela() == null ? null : d.parcela().shortValue();
        this.totalParcelas = d.totalParcelas() == null ? null : d.totalParcelas().shortValue();
        this.valorDocumento = d.valorDocumento();
        this.desconto = desc;
        this.valorPago = vigente;
        this.recolhePrevidencia = d.recolhePrevidencia();
        this.ordemBancaria = Fornecedor.vazioComoNulo(d.ordemBancaria());
        this.observacao = Fornecedor.vazioComoNulo(d.observacao());
    }

    /** Quanto desta retenção continua valendo: o estorno devolve o imposto na mesma proporção do pagamento. */
    public BigDecimal vigente(Retencao r) {
        BigDecimal original = valorDocumento.subtract(desconto);
        return valorPago.compareTo(original) == 0 ? r.getValor()
                : r.getValor().multiply(valorPago).divide(original, 2, RoundingMode.HALF_UP);
    }

    public BigDecimal valorRetido() {
        return retencoes.stream().map(this::vigente).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** O que o fornecedor recebe: o valor pago menos os impostos retidos. */
    public BigDecimal valorLiquido() {
        return valorPago.subtract(valorRetido());
    }

    public List<Retencao> getRetencoes() { return List.copyOf(retencoes); }
    public ProgramacaoDesembolso getProgramacaoDesembolso() { return programacaoDesembolso; }
    public Long getAtesteId() { return atesteId; }
    public TipoDocumentoPagamento getTipoDocumento() { return tipoDocumento; }
    public String getNumeroDocumento() { return numeroDocumento; }
    public LocalDate getDataEmissao() { return dataEmissao; }
    public LocalDate getDataVencimento() { return dataVencimento; }
    public LocalDate getDataPagamento() { return dataPagamento; }
    public Short getParcela() { return parcela; }
    public Short getTotalParcelas() { return totalParcelas; }
    public BigDecimal getValorDocumento() { return valorDocumento; }
    public BigDecimal getDesconto() { return desconto; }
    public BigDecimal getValorPago() { return valorPago; }
    public boolean isRecolhePrevidencia() { return recolhePrevidencia; }
    public String getOrdemBancaria() { return ordemBancaria; }
    public String getObservacao() { return observacao; }
}
