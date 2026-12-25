package br.gov.sp.defensoria.grp.receita.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * Lançamento que diminui uma receita ou transferência já registrada. Conta na data e na competência dele, não nas
 * da receita: por isso um mês fechado não muda. Não se altera nem se exclui. Quando a receita é de ano anterior, a
 * regra do sistema em vigor na data diz onde ele conta ({@link EfeitoAnoAnterior}), e o resultado fica gravado aqui.
 */
@Entity
@Table(schema = "receita", name = "movimento_receita")
public class MovimentoReceita extends EntidadeAuditavel {

    public enum Tipo {
        /** Desfaz um lançamento feito errado. */
        ESTORNO,
        /** Dinheiro devolvido a quem pagou. Na transferência do Tesouro, devolvido ao Tesouro. */
        RESTITUICAO,
        /** Parte da receita que não fica com a Defensoria. */
        DEDUCAO
    }

    public record Dados(Tipo tipo, LocalDate data, Integer competencia, BigDecimal valor, String numeroDocumento,
                        String motivo) {
    }

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "arrecadacao_id", updatable = false)
    private Arrecadacao arrecadacao;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 15)
    private Tipo tipo;

    @Column(nullable = false, updatable = false)
    private short exercicio;

    @Column(nullable = false, updatable = false)
    private short competencia;

    @Column(name = "data_movimento", nullable = false, updatable = false)
    private LocalDate data;

    /** Data em que conta nos totais. Só difere da data quando a regra manda contar no ano da receita. */
    @Column(name = "data_efeito", nullable = false, updatable = false)
    private LocalDate dataEfeito;

    /** Falso quando a regra em vigor na data mandou só registrar. */
    @Column(name = "diminui_receita", nullable = false, updatable = false)
    private boolean diminuiReceita;

    @Column(nullable = false, updatable = false, precision = 15, scale = 2)
    private BigDecimal valor;

    @Column(name = "numero_documento", updatable = false, length = 60)
    private String numeroDocumento;

    @Column(nullable = false, updatable = false, length = 500)
    private String motivo;

    protected MovimentoReceita() {
    }

    MovimentoReceita(Arrecadacao arrecadacao, Dados d, EfeitoAnoAnterior efeito) {
        if (d.motivo() == null || d.motivo().isBlank()) {
            throw new RegraNegocioException("Informe o motivo.");
        }
        if (d.data().isBefore(arrecadacao.getDataCredito())) {
            throw new RegraNegocioException("A data não pode ser anterior à do crédito ("
                    + arrecadacao.getDataCredito().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) + ").");
        }
        this.arrecadacao = arrecadacao;
        this.tipo = d.tipo();
        this.data = d.data();
        this.dataEfeito = dataEfeito(arrecadacao, d, efeito);
        this.diminuiReceita = efeito != EfeitoAnoAnterior.NAO_DIMINUI;
        this.exercicio = (short) dataEfeito.getYear();
        this.competencia = (short) competencia(arrecadacao, d, efeito);
        if (exercicio == arrecadacao.getExercicio() && competencia < arrecadacao.getCompetencia()) {
            throw new RegraNegocioException("O mês de competência não pode ser anterior ao da receita ("
                    + ValoresMensais.MESES.get(arrecadacao.getCompetencia() - 1) + ").");
        }
        this.valor = d.valor();
        this.numeroDocumento = d.numeroDocumento() == null || d.numeroDocumento().isBlank()
                ? null : d.numeroDocumento().trim();
        this.motivo = d.motivo().trim();
    }

    /** O efeito só muda alguma coisa quando o lançamento é de ano diferente do da receita. */
    private static boolean noAnoDaReceita(Arrecadacao a, Dados d, EfeitoAnoAnterior efeito) {
        return efeito == EfeitoAnoAnterior.ANO_DA_RECEITA && d.data().getYear() > a.getExercicio();
    }

    public static LocalDate dataEfeito(Arrecadacao a, Dados d, EfeitoAnoAnterior efeito) {
        return noAnoDaReceita(a, d, efeito) ? LocalDate.of(a.getExercicio(), 12, 31) : d.data();
    }

    /** Sem competência informada, vale o mês da data. No ano da receita, conta em dezembro. */
    public static int competencia(Arrecadacao a, Dados d, EfeitoAnoAnterior efeito) {
        if (noAnoDaReceita(a, d, efeito)) {
            return 12;
        }
        return d.competencia() != null ? d.competencia() : d.data().getMonthValue();
    }

    public Arrecadacao getArrecadacao() { return arrecadacao; }
    public Tipo getTipo() { return tipo; }
    public short getExercicio() { return exercicio; }
    public short getCompetencia() { return competencia; }
    public LocalDate getData() { return data; }
    public LocalDate getDataEfeito() { return dataEfeito; }
    public boolean isDiminuiReceita() { return diminuiReceita; }
    public BigDecimal getValor() { return valor; }
    public String getNumeroDocumento() { return numeroDocumento; }
    public String getMotivo() { return motivo; }
}
