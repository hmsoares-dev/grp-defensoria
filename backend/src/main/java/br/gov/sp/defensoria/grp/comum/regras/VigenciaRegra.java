package br.gov.sp.defensoria.grp.comum.regras;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** Período em que uma regra do sistema valeu de um jeito. Sem fim, é a que vale daqui em diante. */
@Entity
@Table(schema = "comum", name = "regra_vigencia")
public class VigenciaRegra extends EntidadeAuditavel {

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 60)
    private RegraSistema regra;

    @Column(nullable = false, length = 8000)
    private String valor;

    @Column(nullable = false, updatable = false)
    private LocalDate inicio;

    private LocalDate fim;

    @Column(nullable = false, length = 500)
    private String motivo;

    protected VigenciaRegra() {
    }

    VigenciaRegra(RegraSistema regra, String valor, LocalDate inicio, String motivo) {
        this.regra = regra;
        this.valor = valor;
        this.inicio = inicio;
        this.motivo = motivo;
    }

    void encerrar(LocalDate ultimoDia) {
        this.fim = ultimoDia;
    }

    /** Só para pasta ou modelo trocado no próprio dia em que começou. */
    void corrigir(String novo, String novoMotivo) {
        this.valor = novo;
        this.motivo = novoMotivo;
    }

    void reabrir() {
        this.fim = null;
    }

    public RegraSistema getRegra() { return regra; }
    public String getValor() { return valor; }
    public LocalDate getInicio() { return inicio; }
    public LocalDate getFim() { return fim; }
    public String getMotivo() { return motivo; }
}
