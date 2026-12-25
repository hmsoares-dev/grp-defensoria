package br.gov.sp.defensoria.grp.receita.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.Liberacao;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.Trava;
import br.gov.sp.defensoria.grp.comum.UnidadeGestora;
import jakarta.persistence.CascadeType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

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

    /** Valores mês a mês da LOA (a soma é o valor inicial). */
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(schema = "receita", name = "previsao_receita_mes", joinColumns = @JoinColumn(name = "previsao_id"))
    @MapKeyColumn(name = "mes")
    @Column(name = "valor", nullable = false, precision = 15, scale = 2)
    private Map<Short, BigDecimal> meses = new TreeMap<>();

    @OneToMany(mappedBy = "previsao", cascade = {CascadeType.PERSIST, CascadeType.REMOVE})
    @OrderBy("numero ASC")
    private List<RevisaoPrevisao> revisoes = new ArrayList<>();

    protected PrevisaoReceita() {
    }

    /**
     * Cadastra a LOA mês a mês. Meses já fechados não podem receber valor
     * (a previsão desses meses já foi encerrada).
     */
    public PrevisaoReceita(UnidadeGestora unidadeGestora, int exercicio, NaturezaReceita natureza,
                           FonteRecurso fonte, ValoresMensais valores, String atoLoa, Set<Integer> mesesFechados) {
        for (int m : mesesFechados) {
            if (valores.mes(m).signum() != 0) {
                Liberacao.exigir(Trava.MES_FECHADO, "O mês de " + ValoresMensais.MESES.get(m - 1) + " de " + exercicio
                        + " está fechado e não pode receber valor.");
            }
        }
        this.unidadeGestora = unidadeGestora;
        this.exercicio = (short) exercicio;
        this.natureza = natureza;
        this.fonte = fonte;
        this.meses.putAll(valores.comoMapa());
        this.valorInicial = valores.total();
        this.atoLoa = atoLoa;
    }

    /**
     * Registra uma nova revisão com os 12 valores mensais. As anteriores e a LOA ficam como estão.
     * A data da revisão deve cair num mês aberto, e os meses fechados mantêm o valor que tinham.
     */
    public RevisaoPrevisao revisar(LocalDate data, ValoresMensais novos, String ato, String justificativa,
                                   LocalDate hoje, Set<Integer> mesesFechados) {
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
        if (mesesFechados.contains(data.getMonthValue())) {
            Liberacao.exigir(Trava.MES_FECHADO, "O mês de " + ValoresMensais.MESES.get(data.getMonthValue() - 1)
                    + " está fechado. A revisão deve ter data num mês aberto.");
        }
        ValoresMensais atuais = getMesesAtuais();
        for (int m : mesesFechados) {
            if (novos.mes(m).compareTo(atuais.mes(m)) != 0) {
                Liberacao.exigir(Trava.MES_FECHADO, "O mês de " + ValoresMensais.MESES.get(m - 1)
                        + " está fechado e o valor dele não pode mudar.");
            }
        }
        if (novos.mesmosValores(atuais)) {
            throw new RegraNegocioException("Os valores são iguais aos da previsão atual. Nada a revisar.");
        }
        var revisao = new RevisaoPrevisao(this, revisoes.size() + 1, data, getValorAtual(), novos, ato,
                justificativa.trim());
        revisoes.add(revisao);
        return revisao;
    }

    /** Previsão atualizada: a da última revisão, ou a inicial se não houver revisões. */
    public BigDecimal getValorAtual() {
        return revisoes.isEmpty() ? valorInicial : revisoes.getLast().getValorRevisado();
    }

    /** Previsão que valia numa data: a última revisão feita até ela, ou a inicial. */
    public BigDecimal valorEm(LocalDate data) {
        return mesesEm(data).total();
    }

    /** Valores mensais da LOA. */
    public ValoresMensais getMesesIniciais() {
        return ValoresMensais.de(meses);
    }

    /** Valores mensais atualizados (última revisão, ou a LOA). */
    public ValoresMensais getMesesAtuais() {
        return revisoes.isEmpty() ? getMesesIniciais() : revisoes.getLast().getMeses();
    }

    /** Valores mensais que valiam numa data. */
    public ValoresMensais mesesEm(LocalDate data) {
        ValoresMensais valores = getMesesIniciais();
        for (RevisaoPrevisao r : revisoes) {
            if (r.getDataRevisao().isAfter(data)) break;
            valores = r.getMeses();
        }
        return valores;
    }

    public UnidadeGestora getUnidadeGestora() { return unidadeGestora; }
    public short getExercicio() { return exercicio; }
    public NaturezaReceita getNatureza() { return natureza; }
    public FonteRecurso getFonte() { return fonte; }
    public BigDecimal getValorInicial() { return valorInicial; }
    public String getAtoLoa() { return atoLoa; }
    public List<RevisaoPrevisao> getRevisoes() { return Collections.unmodifiableList(revisoes); }
}
