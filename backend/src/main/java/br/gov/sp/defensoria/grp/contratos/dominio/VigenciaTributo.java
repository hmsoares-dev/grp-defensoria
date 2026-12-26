package br.gov.sp.defensoria.grp.contratos.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** Período em que um {@link TributoRetencao} é usado. Sem fim, vale daqui em diante. */
@Entity
@Table(schema = "contratos", name = "vigencia_tributo")
public class VigenciaTributo extends EntidadeAuditavel {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tributo_id", updatable = false)
    private TributoRetencao tributo;

    @Column(nullable = false, updatable = false)
    private LocalDate inicio;

    private LocalDate fim;

    @Column(nullable = false, updatable = false, length = 500)
    private String motivo;

    protected VigenciaTributo() {
    }

    VigenciaTributo(TributoRetencao tributo, LocalDate inicio, String motivo) {
        this.tributo = tributo;
        this.inicio = inicio;
        this.motivo = motivo.trim();
    }

    void encerrar(LocalDate ultimoDia) {
        this.fim = ultimoDia;
    }

    boolean valeEm(LocalDate data) {
        return !data.isBefore(inicio) && (fim == null || !data.isAfter(fim));
    }

    public LocalDate getInicio() { return inicio; }
    public LocalDate getFim() { return fim; }
    public String getMotivo() { return motivo; }
}
