package br.gov.sp.defensoria.grp.receita.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.UnidadeGestora;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Receita prevista de uma UG, num exercício, para uma natureza + fonte.
 * O valor inicial é o da LOA e não muda. Cada revisão ao longo do ano é guardada à parte
 * ({@link RevisaoPrevisao}), de modo que o histórico completo fica preservado.
 */
@Entity
@Table(schema = "receita", name = "previsao_receita")
public class PrevisaoReceita extends EntidadeAuditavel {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "unidade_gestora_id", updatable = false)
    private UnidadeGestora unidadeGestora;

    @Column(nullable = false, updatable = false)
    private short exercicio;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "natureza_id", updatable = false)
    private NaturezaReceita natureza;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fonte_id", updatable = false)
    private FonteRecurso fonte;

    @Column(name = "valor_inicial", nullable = false, updatable = false, precision = 15, scale = 2)
    private BigDecimal valorInicial;

    @Column(name = "ato_loa", length = 120, updatable = false)
    private String atoLoa;

    @OneToMany(mappedBy = "previsao", cascade = CascadeType.PERSIST)
    @OrderBy("numero ASC")
    private List<RevisaoPrevisao> revisoes = new ArrayList<>();

    protected PrevisaoReceita() {
    }

    public PrevisaoReceita(UnidadeGestora unidadeGestora, int exercicio, NaturezaReceita natureza,
                           FonteRecurso fonte, BigDecimal valorInicial, String atoLoa) {
        this.unidadeGestora = unidadeGestora;
        this.exercicio = (short) exercicio;
        this.natureza = natureza;
        this.fonte = fonte;
        this.valorInicial = valorInicial;
        this.atoLoa = atoLoa;
    }

    /** Registra uma nova revisão. As anteriores e o valor inicial ficam como estão. */
    public RevisaoPrevisao revisar(LocalDate data, BigDecimal novoValor, String ato, String justificativa,
                                   LocalDate hoje) {
        if (justificativa == null || justificativa.isBlank()) {
            throw new RegraNegocioException("Informe a justificativa da revisão.");
        }
        if (data.getYear() != exercicio) {
            throw new RegraNegocioException("A data da revisão deve estar dentro do exercício de " + exercicio + ".");
        }
        if (data.isAfter(hoje)) {
            throw new RegraNegocioException("A data da revisão não pode ser futura.");
        }
        RevisaoPrevisao ultima = revisoes.isEmpty() ? null : revisoes.getLast();
        if (ultima != null && data.isBefore(ultima.getDataRevisao())) {
            throw new RegraNegocioException("A data não pode ser anterior à da última revisão ("
                    + ultima.getDataRevisao() + ").");
        }
        BigDecimal atual = getValorAtual();
        if (novoValor.compareTo(atual) == 0) {
            throw new RegraNegocioException("O novo valor é igual à previsão atual. Nada a revisar.");
        }
        var revisao = new RevisaoPrevisao(this, revisoes.size() + 1, data, atual, novoValor, ato, justificativa.trim());
        revisoes.add(revisao);
        return revisao;
    }

    /** Previsão atualizada: a da última revisão, ou a inicial se não houver revisões. */
    public BigDecimal getValorAtual() {
        return revisoes.isEmpty() ? valorInicial : revisoes.getLast().getValorRevisado();
    }

    /** Previsão que valia numa data: a última revisão feita até ela, ou a inicial. */
    public BigDecimal valorEm(LocalDate data) {
        BigDecimal valor = valorInicial;
        for (RevisaoPrevisao r : revisoes) {
            if (r.getDataRevisao().isAfter(data)) break;
            valor = r.getValorRevisado();
        }
        return valor;
    }

    public UnidadeGestora getUnidadeGestora() { return unidadeGestora; }
    public short getExercicio() { return exercicio; }
    public NaturezaReceita getNatureza() { return natureza; }
    public FonteRecurso getFonte() { return fonte; }
    public BigDecimal getValorInicial() { return valorInicial; }
    public String getAtoLoa() { return atoLoa; }
    public List<RevisaoPrevisao> getRevisoes() { return Collections.unmodifiableList(revisoes); }
}
