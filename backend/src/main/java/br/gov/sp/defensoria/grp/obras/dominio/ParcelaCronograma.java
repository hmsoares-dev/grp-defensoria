package br.gov.sp.defensoria.grp.obras.dominio;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Cronograma físico-financeiro: valor previsto de uma etapa da planilha em um mês. */
@Entity
@Table(schema = "obras", name = "cronograma")
public class ParcelaCronograma {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "obra_id", nullable = false, updatable = false)
    private Long obraId;

    @Column(nullable = false, length = 100)
    private String etapa;

    /** Primeiro dia do mês. */
    @Column(nullable = false)
    private LocalDate mes;

    @Column(nullable = false, precision = 17, scale = 2)
    private BigDecimal valor;

    protected ParcelaCronograma() {
    }

    public ParcelaCronograma(Long obraId, String etapa, LocalDate mes, BigDecimal valor) {
        this.obraId = obraId;
        this.etapa = etapa;
        this.mes = mes.withDayOfMonth(1);
        this.valor = valor;
    }

    public Long getId() {
        return id;
    }

    public Long getObraId() {
        return obraId;
    }

    public String getEtapa() {
        return etapa;
    }

    public LocalDate getMes() {
        return mes;
    }

    public BigDecimal getValor() {
        return valor;
    }
}
