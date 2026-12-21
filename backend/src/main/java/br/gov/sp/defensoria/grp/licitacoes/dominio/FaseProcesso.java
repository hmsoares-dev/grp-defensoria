package br.gov.sp.defensoria.grp.licitacoes.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** Histórico das fases do processo: quando cada uma começou e terminou. */
@Entity
@Table(schema = "licitacoes", name = "fase_processo")
public class FaseProcesso extends EntidadeAuditavel {

    @Column(name = "processo_id", nullable = false, updatable = false)
    private Long processoId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 25)
    private Fase fase;

    @Column(nullable = false)
    private LocalDate inicio;

    private LocalDate fim;

    @Column(length = 2000)
    private String observacao;

    protected FaseProcesso() {
    }

    public FaseProcesso(Long processoId, Fase fase, LocalDate inicio, String observacao) {
        this.processoId = processoId;
        this.fase = fase;
        this.inicio = inicio;
        this.observacao = Textos.opcional(observacao, 2000, "A observação");
    }

    public void encerrar(LocalDate fim) {
        this.fim = fim;
    }

    public Long getProcessoId() {
        return processoId;
    }

    public Fase getFase() {
        return fase;
    }

    public LocalDate getInicio() {
        return inicio;
    }

    public LocalDate getFim() {
        return fim;
    }

    public String getObservacao() {
        return observacao;
    }
}
