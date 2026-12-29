package br.gov.sp.defensoria.grp.controleinterno.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** O que a Defensoria faz para atender o registro, com responsável e prazo próprios. */
@Entity
@Table(schema = "controle_interno", name = "providencia")
public class Providencia extends EntidadeAuditavel {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "registro_id", nullable = false, updatable = false)
    private RegistroTce registro;

    @Column(nullable = false, length = 2000)
    private String descricao;

    @Column(length = 150)
    private String responsavel;

    private LocalDate prazo;

    @Column(name = "concluida_em")
    private LocalDate concluidaEm;

    public record Dados(String descricao, String responsavel, LocalDate prazo, LocalDate concluidaEm) {
    }

    protected Providencia() {
    }

    Providencia(RegistroTce registro, Dados d) {
        this.registro = registro;
        preencher(d);
    }

    public void alterar(Dados d) {
        registro.exigirAberto();
        preencher(d);
    }

    private void preencher(Dados d) {
        this.descricao = Textos.obrigatorio(d.descricao(), 2000, "A providência");
        this.responsavel = Textos.opcional(d.responsavel(), 150, "O responsável");
        this.prazo = d.prazo();
        if (d.concluidaEm() != null && d.concluidaEm().isAfter(LocalDate.now())) {
            throw new RegraNegocioException("A data da conclusão não pode ser futura.");
        }
        this.concluidaEm = d.concluidaEm();
    }

    public RegistroTce getRegistro() { return registro; }
    public String getDescricao() { return descricao; }
    public String getResponsavel() { return responsavel; }
    public LocalDate getPrazo() { return prazo; }
    public LocalDate getConcluidaEm() { return concluidaEm; }
}
