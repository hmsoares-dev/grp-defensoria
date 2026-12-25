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
import java.time.Instant;
import java.time.LocalDate;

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

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "natureza_id")
    private NaturezaReceita natureza;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fonte_id")
    private FonteRecurso fonte;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal valor;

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

    public Arrecadacao(UnidadeGestora unidadeGestora, LocalDate dataCredito, int competencia,
                       NaturezaReceita natureza, FonteRecurso fonte, BigDecimal valor,
                       TipoDocumento tipoDocumento, String numeroDocumento, String historico) {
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

    /** Corrige os dados da receita já lançada (só o Administrador Geral; os valores antigos ficam na trilha de auditoria). */
    public void alterar(UnidadeGestora unidadeGestora, LocalDate dataCredito, int competencia, NaturezaReceita natureza,
                        FonteRecurso fonte, BigDecimal valor, TipoDocumento tipoDocumento, String numeroDocumento,
                        String historico) {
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

    /** Estorna o lançamento. O registro continua na base, marcado como estornado, para auditoria. */
    public void estornar(String motivo, String usuario, Instant quando) {
        if (situacao == SituacaoArrecadacao.EXCLUIDA) {
            throw new RegraNegocioException("Esta receita foi excluída.");
        }
        if (situacao == SituacaoArrecadacao.ESTORNADA) {
            throw new RegraNegocioException("Esta receita já foi estornada.");
        }
        if (motivo == null || motivo.isBlank()) {
            throw new RegraNegocioException("Informe o motivo do estorno.");
        }
        this.situacao = SituacaoArrecadacao.ESTORNADA;
        this.motivoEstorno = motivo.trim();
        this.estornadoPor = usuario;
        this.estornadoEm = quando;
    }

    /**
     * Exclusão lógica, só com a tarefa "Exclusão de lançamentos": o lançamento sai das telas e dos totais, mas os dados originais
     * continuam na base, com quem excluiu, quando, o motivo e a situação que tinha antes.
     * Receita estornada não se exclui: ela já está fora dos totais, e o estorno precisa continuar à vista.
     */
    public void excluir(String motivo, String usuario, Instant quando) {
        if (situacao == SituacaoArrecadacao.EXCLUIDA) {
            throw new RegraNegocioException("Esta receita já foi excluída.");
        }
        if (situacao == SituacaoArrecadacao.ESTORNADA) {
            Liberacao.exigir(Trava.RECEITA_ESTORNADA, Trava.RECEITA_ESTORNADA.area(),
                    "Esta receita já foi estornada e está fora dos totais. Ela não pode ser excluída.",
                    "Esta receita já foi estornada e está fora dos totais. Excluída, ela sai das telas e fica só no "
                            + "histórico de exclusões.");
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
