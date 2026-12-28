package br.gov.sp.defensoria.grp.contratos.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Termo aditivo (acréscimo/supressão de valor e/ou prorrogação) ou apostilamento de reajuste
 * (aba "Aditivo/Reajuste" do sistema atual).
 */
@Entity
@Table(schema = "contratos", name = "aditivo")
public class Aditivo extends EntidadeAuditavel {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "contrato_id", updatable = false)
    private Contrato contrato;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    private EspecieAditivo especie;

    @Column(nullable = false, length = 100)
    private String nome;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tipo_aditivo_id")
    private ItemApoio tipoAditivo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "indice_reajuste_id")
    private ItemApoio indiceReajuste;

    @Column(name = "percentual_indice", precision = 7, scale = 4)
    private BigDecimal percentualIndice;

    /** Com sinal: negativo é supressão. */
    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal valor;

    @Column(name = "data_assinatura")
    private LocalDate dataAssinatura;

    @Column(name = "data_publicacao")
    private LocalDate dataPublicacao;

    @Column(name = "data_inicio_vigencia")
    private LocalDate dataInicioVigencia;

    @Column(name = "prazo_vigencia")
    private Integer prazoVigencia;

    @Enumerated(EnumType.STRING)
    @Column(name = "unidade_prazo", length = 10)
    private UnidadePrazo unidadePrazo;

    @Column(name = "data_final")
    private LocalDate dataFinal;

    @Column(name = "com_garantia", nullable = false)
    private boolean comGarantia;

    @Column(name = "garantia_percentual", precision = 5, scale = 2)
    private BigDecimal garantiaPercentual;

    @Column(name = "garantia_valor", precision = 15, scale = 2)
    private BigDecimal garantiaValor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "garantia_modalidade_id")
    private ItemApoio garantiaModalidade;

    @Column(name = "garantia_data_recebimento")
    private LocalDate garantiaDataRecebimento;

    /** Até quando vale a apólice, a fiança ou o título; vazio na caução em dinheiro. */
    @Column(name = "garantia_data_validade")
    private LocalDate garantiaDataValidade;

    /** A garantia será (ou foi) devolvida; sem isso, não há data de devolução. */
    @Column(name = "garantia_com_devolucao", nullable = false)
    private boolean garantiaComDevolucao;

    /** Vazia enquanto a garantia não foi devolvida. */
    @Column(name = "garantia_data_devolucao")
    private LocalDate garantiaDataDevolucao;

    @Column(length = 2000)
    private String observacao;

    public record Dados(String nome, ItemApoio tipoAditivo, ItemApoio indiceReajuste, BigDecimal percentualIndice,
                        BigDecimal valor, LocalDate dataAssinatura, LocalDate dataPublicacao,
                        LocalDate dataInicioVigencia, Integer prazoVigencia, UnidadePrazo unidadePrazo,
                        boolean comGarantia, BigDecimal garantiaPercentual, BigDecimal garantiaValor,
                        ItemApoio garantiaModalidade, LocalDate garantiaDataRecebimento, LocalDate garantiaDataValidade,
                        boolean garantiaComDevolucao, LocalDate garantiaDataDevolucao, String observacao) {
    }

    protected Aditivo() {
    }

    public Aditivo(Contrato contrato, EspecieAditivo especie, Dados d) {
        this.contrato = contrato;
        this.especie = especie;
        definir(d);
    }

    public void alterar(Dados d) {
        definir(d);
    }

    private void definir(Dados d) {
        BigDecimal v = d.valor() == null ? BigDecimal.ZERO : d.valor();
        if (d.dataAssinatura() != null && d.dataPublicacao() != null && d.dataPublicacao().isBefore(d.dataAssinatura())) {
            throw new RegraNegocioException("A data de publicação não pode ser anterior à data de assinatura.");
        }
        if (especie == EspecieAditivo.REAJUSTE) {
            if (d.indiceReajuste() == null || d.percentualIndice() == null) {
                throw new RegraNegocioException("Reajuste: informe o índice e o percentual aplicado.");
            }
            if (d.prazoVigencia() != null) {
                throw new RegraNegocioException("Reajuste não prorroga a vigência. Para prorrogar, use um termo aditivo.");
            }
            this.tipoAditivo = null;
            this.indiceReajuste = d.indiceReajuste().exigirTipo(TipoItemApoio.INDICE_REAJUSTE);
            this.percentualIndice = d.percentualIndice();
        } else {
            if (d.tipoAditivo() == null) {
                throw new RegraNegocioException("Informe o tipo do aditivo.");
            }
            this.tipoAditivo = d.tipoAditivo().exigirTipo(TipoItemApoio.TIPO_ADITIVO);
            this.indiceReajuste = null;
            this.percentualIndice = null;
        }
        if (d.prazoVigencia() != null) {
            if (d.dataInicioVigencia() == null || d.unidadePrazo() == null) {
                throw new RegraNegocioException("Para prorrogar, informe o início e o prazo (em dias ou meses).");
            }
            this.dataInicioVigencia = d.dataInicioVigencia();
            this.prazoVigencia = d.prazoVigencia();
            this.unidadePrazo = d.unidadePrazo();
            this.dataFinal = d.unidadePrazo().dataFinal(d.dataInicioVigencia(), d.prazoVigencia());
        } else {
            this.dataInicioVigencia = d.dataInicioVigencia();
            this.prazoVigencia = null;
            this.unidadePrazo = null;
            this.dataFinal = null;
        }
        if (d.comGarantia()) {
            if (d.garantiaModalidade() == null || (d.garantiaPercentual() == null && d.garantiaValor() == null)) {
                throw new RegraNegocioException("Garantia do aditivo: informe a modalidade e o percentual ou o valor.");
            }
            if (d.garantiaComDevolucao() && d.garantiaDataRecebimento() != null && d.garantiaDataDevolucao() != null
                    && d.garantiaDataDevolucao().isBefore(d.garantiaDataRecebimento())) {
                throw new RegraNegocioException("A devolução da garantia não pode ser anterior ao recebimento.");
            }
        }
        if (d.comGarantia() && d.garantiaDataRecebimento() != null && d.garantiaDataValidade() != null
                && d.garantiaDataValidade().isBefore(d.garantiaDataRecebimento())) {
            throw new RegraNegocioException("A validade da garantia não pode ser anterior ao recebimento.");
        }
        this.nome = d.nome().trim();
        this.valor = v;
        this.dataAssinatura = d.dataAssinatura();
        this.dataPublicacao = d.dataPublicacao();
        this.comGarantia = d.comGarantia();
        this.garantiaPercentual = d.comGarantia() ? d.garantiaPercentual() : null;
        this.garantiaValor = d.comGarantia() ? d.garantiaValor() : null;
        this.garantiaModalidade = d.comGarantia()
                ? d.garantiaModalidade().exigirTipo(TipoItemApoio.MODALIDADE_GARANTIA) : null;
        this.garantiaDataRecebimento = d.comGarantia() ? d.garantiaDataRecebimento() : null;
        this.garantiaDataValidade = d.comGarantia() ? d.garantiaDataValidade() : null;
        this.garantiaComDevolucao = d.comGarantia() && d.garantiaComDevolucao();
        this.garantiaDataDevolucao = garantiaComDevolucao ? d.garantiaDataDevolucao() : null;
        this.observacao = Fornecedor.vazioComoNulo(d.observacao());
    }

    public Contrato getContrato() { return contrato; }
    public EspecieAditivo getEspecie() { return especie; }
    public String getNome() { return nome; }
    public ItemApoio getTipoAditivo() { return tipoAditivo; }
    public ItemApoio getIndiceReajuste() { return indiceReajuste; }
    public BigDecimal getPercentualIndice() { return percentualIndice; }
    public BigDecimal getValor() { return valor; }
    public LocalDate getDataAssinatura() { return dataAssinatura; }
    public LocalDate getDataPublicacao() { return dataPublicacao; }
    public LocalDate getDataInicioVigencia() { return dataInicioVigencia; }
    public Integer getPrazoVigencia() { return prazoVigencia; }
    public UnidadePrazo getUnidadePrazo() { return unidadePrazo; }
    public LocalDate getDataFinal() { return dataFinal; }
    public boolean isComGarantia() { return comGarantia; }
    public BigDecimal getGarantiaPercentual() { return garantiaPercentual; }
    public BigDecimal getGarantiaValor() { return garantiaValor; }
    public ItemApoio getGarantiaModalidade() { return garantiaModalidade; }
    public LocalDate getGarantiaDataRecebimento() { return garantiaDataRecebimento; }
    public LocalDate getGarantiaDataValidade() { return garantiaDataValidade; }
    public boolean isGarantiaComDevolucao() { return garantiaComDevolucao; }
    public LocalDate getGarantiaDataDevolucao() { return garantiaDataDevolucao; }
    public String getObservacao() { return observacao; }
}
