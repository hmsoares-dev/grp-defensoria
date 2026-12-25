package br.gov.sp.defensoria.grp.contratos.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Alíquota de um {@link TributoRetencao} em um período. Sem fim, é a que vale daqui em diante. */
@Entity
@Table(schema = "contratos", name = "aliquota_tributo")
public class AliquotaTributo extends EntidadeAuditavel {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tributo_id", updatable = false)
    private TributoRetencao tributo;

    /** Em %. */
    @Column(nullable = false, updatable = false, precision = 7, scale = 4)
    private BigDecimal aliquota;

    @Column(nullable = false, updatable = false)
    private LocalDate inicio;

    private LocalDate fim;

    @Column(nullable = false, updatable = false, length = 500)
    private String motivo;

    protected AliquotaTributo() {
    }

    AliquotaTributo(TributoRetencao tributo, BigDecimal aliquota, LocalDate inicio, String motivo) {
        this.tributo = tributo;
        this.aliquota = aliquota;
        this.inicio = inicio;
        this.motivo = motivo.trim();
    }

    void encerrar(LocalDate ultimoDia) {
        this.fim = ultimoDia;
    }

    boolean valeEm(LocalDate data) {
        return !data.isBefore(inicio) && (fim == null || !data.isAfter(fim));
    }

    public BigDecimal getAliquota() { return aliquota; }
    public LocalDate getInicio() { return inicio; }
    public LocalDate getFim() { return fim; }
    public String getMotivo() { return motivo; }
}
