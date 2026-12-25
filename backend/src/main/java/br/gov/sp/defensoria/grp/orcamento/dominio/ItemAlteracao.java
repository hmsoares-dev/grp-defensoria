package br.gov.sp.defensoria.grp.orcamento.dominio;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.UnidadeGestora;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.Objects;

/**
 * Item de uma alteração orçamentária: acréscimo ou redução numa dotação existente, ou acréscimo numa dotação
 * nova (crédito especial), que é criada quando a alteração é efetivada.
 */
@Entity
@Table(schema = "orcamento", name = "alteracao_item")
public class ItemAlteracao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "alteracao_id", updatable = false)
    private AlteracaoOrcamentaria alteracao;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10, updatable = false)
    private OperacaoAlteracao operacao;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "dotacao_id")
    private DotacaoInicial dotacao;

    // Dotação nova (só acréscimo): classificação completa
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "unidade_gestora_id", updatable = false)
    private UnidadeGestora unidadeGestora;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "funcao_id", updatable = false)
    private ClassificacaoDespesa funcao;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "subfuncao_id", updatable = false)
    private ClassificacaoDespesa subfuncao;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "programa_id", updatable = false)
    private ClassificacaoDespesa programa;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "acao_id", updatable = false)
    private ClassificacaoDespesa acao;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "natureza_id", updatable = false)
    private ClassificacaoDespesa natureza;

    @Column(name = "fonte_id", updatable = false)
    private Long fonteId;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal valor;

    protected ItemAlteracao() {
    }

    /** Acréscimo ou redução numa dotação que já existe. */
    public static ItemAlteracao naDotacao(OperacaoAlteracao operacao, DotacaoInicial dotacao, BigDecimal valor) {
        var i = new ItemAlteracao();
        i.operacao = operacao;
        i.dotacao = dotacao;
        i.valor = exigirPositivo(valor);
        return i;
    }

    /** Acréscimo numa dotação nova (ainda não existe na LOA). */
    public static ItemAlteracao novaDotacao(UnidadeGestora ug, ClassificacaoDespesa funcao, ClassificacaoDespesa subfuncao,
                                            ClassificacaoDespesa programa, ClassificacaoDespesa acao,
                                            ClassificacaoDespesa natureza, Long fonteId, BigDecimal valor) {
        DotacaoInicial.exigirTipos(funcao, subfuncao, programa, acao, natureza);
        var i = new ItemAlteracao();
        i.operacao = OperacaoAlteracao.ACRESCIMO;
        i.unidadeGestora = ug;
        i.funcao = funcao;
        i.subfuncao = subfuncao;
        i.programa = programa;
        i.acao = acao;
        i.natureza = natureza;
        i.fonteId = fonteId;
        i.valor = exigirPositivo(valor);
        return i;
    }

    void vincular(AlteracaoOrcamentaria alteracao) {
        this.alteracao = alteracao;
    }

    /** Na efetivação, a dotação nova passa a existir e o item aponta para ela. */
    public void dotacaoCriada(DotacaoInicial nova) {
        this.dotacao = nova;
    }

    /** Ao reabrir a alteração, a dotação que ela criou deixa de existir. */
    public void dotacaoDesfeita() {
        this.dotacao = null;
    }

    public void alterarValor(BigDecimal novo) {
        alteracao.exigirRascunho();
        this.valor = exigirPositivo(novo);
    }

    private static BigDecimal exigirPositivo(BigDecimal v) {
        if (v == null || v.signum() <= 0) {
            throw new RegraNegocioException("O valor do item deve ser maior que zero.");
        }
        return v;
    }

    /** Item de dotação nova ainda não efetivada (a dotação só existe depois). */
    public boolean isDotacaoNova() {
        return unidadeGestora != null;
    }

    /** Mesma UG, programa de trabalho, natureza e fonte de outro item de dotação nova. */
    boolean mesmaClassificacao(ItemAlteracao o) {
        return isDotacaoNova() && o.isDotacaoNova()
                && unidadeGestora.getId().equals(o.unidadeGestora.getId())
                && funcao.getId().equals(o.funcao.getId()) && subfuncao.getId().equals(o.subfuncao.getId())
                && programa.getId().equals(o.programa.getId()) && acao.getId().equals(o.acao.getId())
                && natureza.getId().equals(o.natureza.getId()) && Objects.equals(fonteId, o.fonteId);
    }

    /** Programa de trabalho da dotação (existente ou nova). */
    public String getProgramaTrabalho() {
        if (dotacao != null) {
            return dotacao.getProgramaTrabalho();
        }
        return funcao.getCodigo() + "." + subfuncao.getCodigo() + "." + programa.getCodigo() + "." + acao.getCodigo();
    }

    public Long getId() { return id; }
    public AlteracaoOrcamentaria getAlteracao() { return alteracao; }
    public OperacaoAlteracao getOperacao() { return operacao; }
    public DotacaoInicial getDotacao() { return dotacao; }
    public UnidadeGestora getUnidadeGestora() { return dotacao != null ? dotacao.getUnidadeGestora() : unidadeGestora; }
    public ClassificacaoDespesa getFuncao() { return dotacao != null ? dotacao.getFuncao() : funcao; }
    public ClassificacaoDespesa getSubfuncao() { return dotacao != null ? dotacao.getSubfuncao() : subfuncao; }
    public ClassificacaoDespesa getPrograma() { return dotacao != null ? dotacao.getPrograma() : programa; }
    public ClassificacaoDespesa getAcao() { return dotacao != null ? dotacao.getAcao() : acao; }
    public ClassificacaoDespesa getNatureza() { return dotacao != null ? dotacao.getNatureza() : natureza; }
    public Long getFonteId() { return dotacao != null ? dotacao.getFonteId() : fonteId; }
    public BigDecimal getValor() { return valor; }
}
