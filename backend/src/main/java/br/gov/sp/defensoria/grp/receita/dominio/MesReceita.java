package br.gov.sp.defensoria.grp.receita.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.YearMonth;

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

    /** Motivo da última reabertura; os anteriores ficam na trilha de auditoria. */
    @Column(name = "motivo_reabertura", length = 500)
    private String motivoReabertura;

    protected MesReceita() {
    }

    public MesReceita(int exercicio, int mes) {
        this.exercicio = (short) exercicio;
        this.mes = (short) mes;
    }

    /** Fecha o mês. Mês que ainda não começou não pode ser fechado. */
    public void fechar(YearMonth atual) {
        if (YearMonth.of(exercicio, mes).isAfter(atual)) {
            throw new RegraNegocioException("O mês de " + ValoresMensais.MESES.get(mes - 1) + " de " + exercicio
                    + " ainda não começou e não pode ser fechado.");
        }
        this.fechado = true;
        this.motivoReabertura = null;
    }

    public void reabrir(String motivo) {
        if (motivo == null || motivo.isBlank()) {
            throw new RegraNegocioException("Informe o motivo da reabertura.");
        }
        this.fechado = false;
        this.motivoReabertura = motivo.trim();
    }

    public short getExercicio() { return exercicio; }
    public short getMes() { return mes; }
    public boolean isFechado() { return fechado; }
    public String getMotivoReabertura() { return motivoReabertura; }
}
