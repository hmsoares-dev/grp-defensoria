package br.gov.sp.defensoria.grp.comum.regras;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.MonthDay;
import java.time.temporal.ChronoUnit;

/**
 * Dia sem expediente (feriado ou ponto facultativo), que não conta nos prazos em dias úteis. Sábado e domingo não
 * precisam de cadastro. Vale entre "inicio" e "fim": um feriado que deixa de existir continua valendo no passado.
 */
@Entity
@Table(schema = "comum", name = "dia_nao_util")
public class DiaNaoUtil extends EntidadeAuditavel {

    /** Quando o dia cai: todo ano na mesma data, a tantos dias da Páscoa, ou só em uma data. */
    public enum Tipo { TODO_ANO, PASCOA, DATA_UNICA }

    @Column(nullable = false, length = 100)
    private String nome;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 10)
    private Tipo tipo;

    @Column(updatable = false)
    private Short dia;

    @Column(updatable = false)
    private Short mes;

    /** Dias a partir do domingo de Páscoa (negativo = antes). */
    @Column(name = "dias_da_pascoa", updatable = false)
    private Short diasDaPascoa;

    @Column(nullable = false, updatable = false)
    private LocalDate inicio;

    private LocalDate fim;

    @Column(nullable = false, updatable = false, length = 500)
    private String motivo;

    @Column(name = "motivo_fim", length = 500)
    private String motivoFim;

    /** @param data só em DATA_UNICA @param inicio primeiro dia em que vale; em DATA_UNICA é a própria data */
    public record Dados(String nome, Tipo tipo, Integer dia, Integer mes, Integer diasDaPascoa, LocalDate data,
                        LocalDate inicio, String motivo) {
    }

    protected DiaNaoUtil() {
    }

    DiaNaoUtil(Dados d) {
        this.nome = d.nome().trim();
        this.tipo = d.tipo();
        this.motivo = d.motivo().trim();
        switch (tipo) {
            case TODO_ANO -> {
                if (d.dia() == null || d.mes() == null || d.mes() < 1 || d.mes() > 12 || d.dia() < 1
                        || d.dia() > java.time.Month.of(d.mes()).maxLength()) {
                    throw new RegraNegocioException("Informe um dia e um mês válidos.");
                }
                this.dia = d.dia().shortValue();
                this.mes = d.mes().shortValue();
                this.inicio = d.inicio();
            }
            case PASCOA -> {
                if (d.diasDaPascoa() == null || Math.abs(d.diasDaPascoa()) > 100) {
                    throw new RegraNegocioException("Informe a quantos dias da Páscoa o feriado cai (de -100 a 100).");
                }
                this.diasDaPascoa = d.diasDaPascoa().shortValue();
                this.inicio = d.inicio();
            }
            case DATA_UNICA -> {
                this.inicio = d.data();
                this.fim = d.data();
            }
        }
        if (inicio == null) {
            throw new RegraNegocioException(tipo == Tipo.DATA_UNICA ? "Informe a data." : "Informe a partir de quando vale.");
        }
    }

    void encerrar(LocalDate ultimoDia, String motivo) {
        this.fim = ultimoDia;
        this.motivoFim = motivo.trim();
    }

    /** Se este cadastro torna o dia não útil. */
    boolean cai(LocalDate d) {
        if (d.isBefore(inicio) || fim != null && d.isAfter(fim)) {
            return false;
        }
        return switch (tipo) {
            case TODO_ANO -> MonthDay.from(d).equals(MonthDay.of(mes, dia));
            case PASCOA -> ChronoUnit.DAYS.between(DiasUteis.pascoa(d.getYear()), d) == diasDaPascoa;
            case DATA_UNICA -> d.equals(inicio);
        };
    }

    public String getNome() { return nome; }
    public Tipo getTipo() { return tipo; }
    public Short getDia() { return dia; }
    public Short getMes() { return mes; }
    public Short getDiasDaPascoa() { return diasDaPascoa; }
    public LocalDate getInicio() { return inicio; }
    public LocalDate getFim() { return fim; }
    public String getMotivo() { return motivo; }
    public String getMotivoFim() { return motivoFim; }
}
