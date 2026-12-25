package br.gov.sp.defensoria.grp.orcamento.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.UnidadeGestora;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/**
 * Despesa fixada na LOA: valor de uma UG para um programa de trabalho
 * (função, subfunção, programa, ação), natureza da despesa e fonte de recurso.
 */
@Entity
@Table(schema = "orcamento", name = "dotacao_inicial")
public class DotacaoInicial extends EntidadeAuditavel {

    /** Nome no banco, para a trava de saldo. */
    public static final String TABELA = "orcamento.dotacao_inicial";

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "loa_id", updatable = false)
    private Loa loa;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "unidade_gestora_id", updatable = false)
    private UnidadeGestora unidadeGestora;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "funcao_id", updatable = false)
    private ClassificacaoDespesa funcao;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "subfuncao_id", updatable = false)
    private ClassificacaoDespesa subfuncao;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "programa_id", updatable = false)
    private ClassificacaoDespesa programa;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "acao_id", updatable = false)
    private ClassificacaoDespesa acao;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "natureza_id", updatable = false)
    private ClassificacaoDespesa natureza;

    /** Fonte de recurso (tabela do módulo de Receita). */
    @Column(name = "fonte_id", nullable = false, updatable = false)
    private Long fonteId;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal valor;

    /** Alteração orçamentária (crédito especial/extraordinário) que criou a dotação; nula se veio da LOA. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "alteracao_id", updatable = false)
    private AlteracaoOrcamentaria alteracao;

    protected DotacaoInicial() {
    }

    /** Dotação criada ao efetivar um crédito especial/extraordinário: valor inicial zero, o valor vem do crédito. */
    public static DotacaoInicial criadaPor(AlteracaoOrcamentaria alteracao, ItemAlteracao item) {
        var d = new DotacaoInicial();
        d.loa = alteracao.getLoa();
        d.unidadeGestora = item.getUnidadeGestora();
        d.funcao = item.getFuncao();
        d.subfuncao = item.getSubfuncao();
        d.programa = item.getPrograma();
        d.acao = item.getAcao();
        d.natureza = item.getNatureza();
        d.fonteId = item.getFonteId();
        d.valor = BigDecimal.ZERO;
        d.alteracao = alteracao;
        return d;
    }

    public DotacaoInicial(Loa loa, UnidadeGestora unidadeGestora, ClassificacaoDespesa funcao,
                          ClassificacaoDespesa subfuncao, ClassificacaoDespesa programa, ClassificacaoDespesa acao,
                          ClassificacaoDespesa natureza, Long fonteId, BigDecimal valor) {
        loa.exigirEmElaboracao();
        exigirTipos(funcao, subfuncao, programa, acao, natureza);
        this.loa = loa;
        this.unidadeGestora = unidadeGestora;
        this.funcao = funcao;
        this.subfuncao = subfuncao;
        this.programa = programa;
        this.acao = acao;
        this.natureza = natureza;
        this.fonteId = fonteId;
        this.valor = exigirPositivo(valor);
    }

    public void alterarValor(BigDecimal novo) {
        loa.exigirEmElaboracao();
        this.valor = exigirPositivo(novo);
    }

    private static BigDecimal exigirPositivo(BigDecimal v) {
        if (v == null || v.signum() <= 0) {
            throw new RegraNegocioException("O valor da dotação deve ser maior que zero.");
        }
        return v;
    }

    static void exigirTipos(ClassificacaoDespesa funcao, ClassificacaoDespesa subfuncao, ClassificacaoDespesa programa,
                            ClassificacaoDespesa acao, ClassificacaoDespesa natureza) {
        exigirTipo(funcao, TipoClassificacaoDespesa.FUNCAO);
        exigirTipo(subfuncao, TipoClassificacaoDespesa.SUBFUNCAO);
        exigirTipo(programa, TipoClassificacaoDespesa.PROGRAMA);
        exigirTipo(acao, TipoClassificacaoDespesa.ACAO);
        exigirTipo(natureza, TipoClassificacaoDespesa.NATUREZA);
    }

    private static void exigirTipo(ClassificacaoDespesa c, TipoClassificacaoDespesa tipo) {
        if (c.getTipo() != tipo) {
            throw new RegraNegocioException("O código " + c.getCodigo() + " não é uma " + tipo.nome() + ".");
        }
    }

    /** Programa de trabalho no formato função.subfunção.programa.ação (ex.: 03.092.4800.5678). */
    public String getProgramaTrabalho() {
        return funcao.getCodigo() + "." + subfuncao.getCodigo() + "." + programa.getCodigo() + "." + acao.getCodigo();
    }

    public Loa getLoa() { return loa; }
    public UnidadeGestora getUnidadeGestora() { return unidadeGestora; }
    public ClassificacaoDespesa getFuncao() { return funcao; }
    public ClassificacaoDespesa getSubfuncao() { return subfuncao; }
    public ClassificacaoDespesa getPrograma() { return programa; }
    public ClassificacaoDespesa getAcao() { return acao; }
    public ClassificacaoDespesa getNatureza() { return natureza; }
    public Long getFonteId() { return fonteId; }
    public BigDecimal getValor() { return valor; }
    public AlteracaoOrcamentaria getAlteracao() { return alteracao; }
}
