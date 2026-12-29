package br.gov.sp.defensoria.grp.controleinterno.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** Cada mudança de situação do registro. Nunca se altera. */
@Entity
@Table(schema = "controle_interno", name = "historico_registro")
public class HistoricoRegistro extends EntidadeAuditavel {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "registro_id", nullable = false, updatable = false)
    private RegistroTce registro;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    private SituacaoRegistro situacao;

    @Column(nullable = false, updatable = false)
    private LocalDate data;

    @Column(updatable = false, length = 2000)
    private String observacao;

    protected HistoricoRegistro() {
    }

    HistoricoRegistro(RegistroTce registro, SituacaoRegistro situacao, LocalDate data, String observacao) {
        this.registro = registro;
        this.situacao = situacao;
        this.data = data;
        this.observacao = observacao;
    }

    public SituacaoRegistro getSituacao() { return situacao; }
    public LocalDate getData() { return data; }
    public String getObservacao() { return observacao; }
}
