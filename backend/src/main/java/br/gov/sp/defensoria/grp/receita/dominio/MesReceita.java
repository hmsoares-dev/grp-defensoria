package br.gov.sp.defensoria.grp.receita.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** Situação de um mês da receita (previsto e arrecadado). Sem registro, o mês está aberto. */
@Entity
@Table(schema = "receita", name = "mes_receita")
public class MesReceita extends EntidadeAuditavel {

    @Column(nullable = false, updatable = false)
    private short exercicio;

    @Column(nullable = false, updatable = false)
    private short mes;

    @Column(nullable = false)
    private boolean fechado;

    protected MesReceita() {
    }

    public MesReceita(int exercicio, int mes) {
        this.exercicio = (short) exercicio;
        this.mes = (short) mes;
    }

    public void definirFechado(boolean fechado) {
        this.fechado = fechado;
    }

    public short getExercicio() { return exercicio; }
    public short getMes() { return mes; }
    public boolean isFechado() { return fechado; }
}
