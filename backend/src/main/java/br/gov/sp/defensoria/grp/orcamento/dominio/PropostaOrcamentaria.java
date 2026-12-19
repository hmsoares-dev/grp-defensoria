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
 * Valores propostos para uma dotação antes da LOA: POS (Proposta Orçamentária Setorial, feita pela Defensoria)
 * e PLOA (Projeto da LOA, enviado pelo Governo à ALESP). A chave é a mesma da dotação da LOA
 * (exercício, UG, programa de trabalho, natureza e fonte), para comparar as três etapas linha a linha.
 */
@Entity
@Table(schema = "orcamento", name = "proposta_orcamentaria")
public class PropostaOrcamentaria extends EntidadeAuditavel {

    @Column(nullable = false, updatable = false)
    private short exercicio;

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

    @Column(name = "fonte_id", nullable = false, updatable = false)
    private Long fonteId;

    @Column(name = "valor_pos", precision = 15, scale = 2)
    private BigDecimal valorPos;

    @Column(name = "valor_ploa", precision = 15, scale = 2)
    private BigDecimal valorPloa;

    protected PropostaOrcamentaria() {
    }

    public PropostaOrcamentaria(int exercicio, UnidadeGestora unidadeGestora, ClassificacaoDespesa funcao,
                                ClassificacaoDespesa subfuncao, ClassificacaoDespesa programa, ClassificacaoDespesa acao,
                                ClassificacaoDespesa natureza, Long fonteId, BigDecimal valorPos, BigDecimal valorPloa) {
        DotacaoInicial.exigirTipos(funcao, subfuncao, programa, acao, natureza);
        this.exercicio = (short) exercicio;
        this.unidadeGestora = unidadeGestora;
        this.funcao = funcao;
        this.subfuncao = subfuncao;
        this.programa = programa;
        this.acao = acao;
        this.natureza = natureza;
        this.fonteId = fonteId;
        alterarValores(valorPos, valorPloa);
    }

    /** Valor vazio (nulo) = ainda não informado; zero = a etapa não previu nada para a dotação. */
    public void alterarValores(BigDecimal pos, BigDecimal ploa) {
        if (pos == null && ploa == null) {
            throw new RegraNegocioException("Informe o valor da POS, da PLOA ou dos dois.");
        }
        if ((pos != null && pos.signum() < 0) || (ploa != null && ploa.signum() < 0)) {
            throw new RegraNegocioException("Os valores da POS e da PLOA não podem ser negativos.");
        }
        this.valorPos = pos;
        this.valorPloa = ploa;
    }

    public int getExercicio() { return exercicio; }
    public UnidadeGestora getUnidadeGestora() { return unidadeGestora; }
    public ClassificacaoDespesa getFuncao() { return funcao; }
    public ClassificacaoDespesa getSubfuncao() { return subfuncao; }
    public ClassificacaoDespesa getPrograma() { return programa; }
    public ClassificacaoDespesa getAcao() { return acao; }
    public ClassificacaoDespesa getNatureza() { return natureza; }
    public Long getFonteId() { return fonteId; }
    public BigDecimal getValorPos() { return valorPos; }
    public BigDecimal getValorPloa() { return valorPloa; }
}
