package br.gov.sp.defensoria.grp.receita.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.Liberacao;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.Trava;
import br.gov.sp.defensoria.grp.comum.UnidadeGestora;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

/** Receita arrecadada: um registro por crédito (documento) recebido. Correções por estorno; exclusão lógica só com a tarefa "Exclusão de lançamentos". */
@Entity
@Table(schema = "receita", name = "arrecadacao")
public class Arrecadacao extends EntidadeAuditavel {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "unidade_gestora_id")
    private UnidadeGestora unidadeGestora;

    @Column(nullable = false)
    private short exercicio;

    @Column(nullable = false)
    private short competencia;

    @Column(name = "data_credito", nullable = false)
    private LocalDate dataCredito;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 25)
    private TipoLancamento tipo;

    /** Vazia na transferência do Tesouro, que não é receita orçamentária. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "natureza_id")
    private NaturezaReceita natureza;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fonte_id")
    private FonteRecurso fonte;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal valor;

    /** Soma dos estornos, restituições e deduções. */
    @Column(name = "valor_devolvido", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorDevolvido = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_documento", nullable = false, length = 20)
    private TipoDocumento tipoDocumento;

    @Column(name = "numero_documento", length = 60)
    private String numeroDocumento;

    @Column(length = 500)
    private String historico;

    @Column(nullable = false, length = 15)
    private String origem = "MANUAL";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private SituacaoArrecadacao situacao = SituacaoArrecadacao.REGISTRADA;

    @Column(name = "estornado_em")
    private Instant estornadoEm;

    @Column(name = "estornado_por", length = 100)
    private String estornadoPor;

    @Column(name = "motivo_estorno", length = 500)
    private String motivoEstorno;

    @Column(name = "excluido_em")
    private Instant excluidoEm;

    @Column(name = "excluido_por", length = 100)
    private String excluidoPor;

    @Column(name = "motivo_exclusao", length = 500)
    private String motivoExclusao;

    @Enumerated(EnumType.STRING)
    @Column(name = "situacao_anterior_exclusao", length = 15)
    private SituacaoArrecadacao situacaoAnteriorExclusao;

    protected Arrecadacao() {
    }

    /** Sem natureza, o lançamento é uma transferência do Tesouro. */
    public Arrecadacao(UnidadeGestora unidadeGestora, LocalDate dataCredito, int competencia,
                       NaturezaReceita natureza, FonteRecurso fonte, BigDecimal valor,
                       TipoDocumento tipoDocumento, String numeroDocumento, String historico) {
        this.unidadeGestora = unidadeGestora;
        this.dataCredito = dataCredito;
        this.exercicio = (short) dataCredito.getYear();
        this.competencia = (short) competencia;
        this.tipo = natureza == null ? TipoLancamento.TRANSFERENCIA_TESOURO : TipoLancamento.RECEITA;
        this.natureza = natureza;
        this.fonte = fonte;
        this.valor = valor;
        this.tipoDocumento = tipoDocumento;
        this.numeroDocumento = numeroDocumento;
        this.historico = historico;
    }

    /**
     * Corrige os dados da receita já lançada (só o Administrador Geral; os valores antigos ficam na trilha de auditoria).
     * O que já foi estornado, restituído ou deduzido limita a correção, e nem o Administrador Geral passa por isso.
     *
     * @param movimentos os lançamentos já feitos sobre esta receita
     */
    public void alterar(UnidadeGestora unidadeGestora, LocalDate dataCredito, int competencia, NaturezaReceita natureza,
                        FonteRecurso fonte, BigDecimal valor, TipoDocumento tipoDocumento, String numeroDocumento,
                        String historico, List<MovimentoReceita> movimentos) {
        if (situacao == SituacaoArrecadacao.ESTORNADA) {
            throw new RegraNegocioException("Esta receita já foi estornada e não pode ser alterada.");
        }
        if ((natureza == null) != isTransferencia()) {
            throw new RegraNegocioException("Receita não vira transferência do Tesouro, nem o contrário. Estorne e lance de novo.");
        }
        if (valor.compareTo(valorDevolvido) < 0) {
            throw new RegraNegocioException("O valor não pode ficar menor que o já estornado, restituído ou deduzido ("
                    + NumberFormat.getCurrencyInstance(Locale.of("pt", "BR")).format(valorDevolvido) + ").");
        }
        if (!movimentos.isEmpty() && dataCredito.getYear() != exercicio) {
            throw new RegraNegocioException("Esta receita tem estorno, restituição ou dedução e não pode mudar de ano.");
        }
        if (movimentos.stream().anyMatch(m -> m.getData().isBefore(dataCredito)
                || m.getExercicio() == exercicio && m.getCompetencia() < competencia)) {
            throw new RegraNegocioException("A data e o mês de competência não podem passar dos do primeiro estorno, restituição ou dedução.");
        }
        this.unidadeGestora = unidadeGestora;
        this.dataCredito = dataCredito;
        this.exercicio = (short) dataCredito.getYear();
        this.competencia = (short) competencia;
        this.natureza = natureza;
        this.fonte = fonte;
        this.valor = valor;
        this.tipoDocumento = tipoDocumento;
        this.numeroDocumento = numeroDocumento;
        this.historico = historico;
    }

    /**
     * Registra um estorno, uma restituição ou uma dedução, no todo ou em parte. O valor recebido não muda; o
     * lançamento novo é que diminui os totais, na data e na competência dele.
     *
     * @param efeito onde conta, se a receita for de ano anterior
     * @param soTemEstornos se nenhuma restituição ou dedução foi lançada antes
     */
    public MovimentoReceita movimentar(MovimentoReceita.Dados d, EfeitoAnoAnterior efeito, boolean soTemEstornos, String usuario, Instant quando) {
        if (situacao == SituacaoArrecadacao.EXCLUIDA) {
            throw new RegraNegocioException("Esta receita foi excluída.");
        }
        if (situacao == SituacaoArrecadacao.ESTORNADA) {
            throw new RegraNegocioException("Esta receita já foi estornada.");
        }
        if (isTransferencia() && d.tipo() == MovimentoReceita.Tipo.DEDUCAO) {
            throw new RegraNegocioException("Transferência do Tesouro não tem dedução. Use estorno ou devolução.");
        }
        if (d.valor() == null || d.valor().signum() <= 0) {
            throw new RegraNegocioException("Informe o valor.");
        }
        if (d.valor().compareTo(getValorLiquido()) > 0) {
            throw new RegraNegocioException("O valor passa do que resta desta receita ("
                    + NumberFormat.getCurrencyInstance(Locale.of("pt", "BR")).format(getValorLiquido()) + ").");
        }
        MovimentoReceita m = new MovimentoReceita(this, d, efeito);
        // estornada é só a que foi desfeita por inteiro; restituição ou dedução total não apaga que a receita existiu
        if (d.tipo() == MovimentoReceita.Tipo.ESTORNO && soTemEstornos && d.valor().compareTo(getValorLiquido()) == 0) {
            this.situacao = SituacaoArrecadacao.ESTORNADA;
            this.motivoEstorno = m.getMotivo();
            this.estornadoPor = usuario;
            this.estornadoEm = quando;
        }
        this.valorDevolvido = valorDevolvido.add(d.valor());
        return m;
    }

    /**
     * Exclusão lógica, só com a tarefa "Exclusão de lançamentos": o lançamento sai das telas e dos totais, mas os dados originais
     * continuam na base, com quem excluiu, quando, o motivo e a situação que tinha antes.
     * Receita com estorno, restituição ou dedução só o Administrador Geral exclui, e esses lançamentos saem junto.
     */
    public void excluir(String motivo, String usuario, Instant quando) {
        if (situacao == SituacaoArrecadacao.EXCLUIDA) {
            throw new RegraNegocioException("Esta receita já foi excluída.");
        }
        if (valorDevolvido.signum() > 0) {
            Liberacao.exigir(Trava.RECEITA_ESTORNADA, Trava.RECEITA_ESTORNADA.area(),
                    "Esta receita tem estorno, restituição ou dedução e não pode ser excluída.",
                    "Esta receita tem estorno, restituição ou dedução. Excluída, ela sai das telas e dos totais junto com "
                            + "esses lançamentos e fica só no histórico de exclusões.");
        }
        if (motivo == null || motivo.isBlank()) {
            throw new RegraNegocioException("Informe o motivo da exclusão.");
        }
        this.situacaoAnteriorExclusao = situacao;
        this.situacao = SituacaoArrecadacao.EXCLUIDA;
        this.motivoExclusao = motivo.trim();
        this.excluidoPor = usuario;
        this.excluidoEm = quando;
    }

    public boolean isExcluida() { return situacao == SituacaoArrecadacao.EXCLUIDA; }

    public UnidadeGestora getUnidadeGestora() { return unidadeGestora; }
    public short getExercicio() { return exercicio; }
    public short getCompetencia() { return competencia; }
    public LocalDate getDataCredito() { return dataCredito; }
    public NaturezaReceita getNatureza() { return natureza; }
    public FonteRecurso getFonte() { return fonte; }
    public BigDecimal getValor() { return valor; }
    public BigDecimal getValorDevolvido() { return valorDevolvido; }
    public BigDecimal getValorLiquido() { return valor.subtract(valorDevolvido); }
    public TipoLancamento getTipo() { return tipo; }
    public boolean isTransferencia() { return tipo == TipoLancamento.TRANSFERENCIA_TESOURO; }
    public TipoDocumento getTipoDocumento() { return tipoDocumento; }
    public String getNumeroDocumento() { return numeroDocumento; }
    public String getHistorico() { return historico; }
    public String getOrigem() { return origem; }
    public SituacaoArrecadacao getSituacao() { return situacao; }
    public Instant getEstornadoEm() { return estornadoEm; }
    public String getEstornadoPor() { return estornadoPor; }
    public String getMotivoEstorno() { return motivoEstorno; }
    public Instant getExcluidoEm() { return excluidoEm; }
    public String getExcluidoPor() { return excluidoPor; }
    public String getMotivoExclusao() { return motivoExclusao; }
    public SituacaoArrecadacao getSituacaoAnteriorExclusao() { return situacaoAnteriorExclusao; }
}
