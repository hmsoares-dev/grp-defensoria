package br.gov.sp.defensoria.grp.receita.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Uma revisão da receita prevista. Registro imutável: nunca é alterado nem apagado. */
@Entity
@Table(schema = "receita", name = "revisao_previsao")
public class RevisaoPrevisao extends EntidadeAuditavel {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "previsao_id", updatable = false)
    private PrevisaoReceita previsao;

    @Column(nullable = false, updatable = false)
    private short numero;

    @Column(name = "data_revisao", nullable = false, updatable = false)
    private LocalDate dataRevisao;

    @Column(name = "valor_anterior", nullable = false, updatable = false, precision = 15, scale = 2)
    private BigDecimal valorAnterior;

    @Column(name = "valor_revisado", nullable = false, updatable = false, precision = 15, scale = 2)
    private BigDecimal valorRevisado;

    @Column(length = 120, updatable = false)
    private String ato;

    @Column(nullable = false, length = 500, updatable = false)
    private String justificativa;

    protected RevisaoPrevisao() {
    }

    RevisaoPrevisao(PrevisaoReceita previsao, int numero, LocalDate dataRevisao, BigDecimal valorAnterior,
                    BigDecimal valorRevisado, String ato, String justificativa) {
        this.previsao = previsao;
        this.numero = (short) numero;
        this.dataRevisao = dataRevisao;
        this.valorAnterior = valorAnterior;
        this.valorRevisado = valorRevisado;
        this.ato = ato;
        this.justificativa = justificativa;
    }

    /** Quanto a revisão acrescentou (positivo) ou reduziu (negativo). */
    public BigDecimal getDiferenca() {
        return valorRevisado.subtract(valorAnterior);
    }

    public PrevisaoReceita getPrevisao() { return previsao; }
    public short getNumero() { return numero; }
    public LocalDate getDataRevisao() { return dataRevisao; }
    public BigDecimal getValorAnterior() { return valorAnterior; }
    public BigDecimal getValorRevisado() { return valorRevisado; }
    public String getAto() { return ato; }
    public String getJustificativa() { return justificativa; }
}
