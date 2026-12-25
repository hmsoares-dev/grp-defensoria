package br.gov.sp.defensoria.grp.contratos.fiscalizacao;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.contratos.dominio.Contrato;
import br.gov.sp.defensoria.grp.contratos.dominio.DespesaSemContrato;
import br.gov.sp.defensoria.grp.contratos.dominio.Responsavel;
import br.gov.sp.defensoria.grp.contratos.dominio.TipoDocumentoPagamento;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Ateste de uma fatura ou nota fiscal do contrato ou da despesa sem contrato. No contrato: avaliação do IMR no mês (glosa calculada pelas faixas),
 * glosa adicional com motivo e o valor atestado para pagamento. Depois de atestado, fica travado; só quem tem
 * acesso completo ao módulo reabre. A despesa sem contrato não tem IMR, multas nem fiscal designado: quem atesta é
 * informado por nome e cargo.
 */
@Entity
@Table(schema = "contratos", name = "ateste")
public class Ateste extends EntidadeAuditavel {

    public enum Situacao {
        RASCUNHO, ATESTADO
    }

    /** Resultado de um indicador do IMR no mês, com a glosa da faixa em que caiu. */
    @Embeddable
    public static class Resultado {

        @ManyToOne(fetch = FetchType.LAZY, optional = false)
        @JoinColumn(name = "indicador_id")
        private IndicadorImr indicador;

        @Column(nullable = false, precision = 15, scale = 4)
        private BigDecimal resultado;

        @Column(name = "percentual_glosa", nullable = false, precision = 7, scale = 4)
        private BigDecimal percentualGlosa;

        @Column(length = 1000)
        private String justificativa;

        protected Resultado() {
        }

        Resultado(IndicadorImr indicador, BigDecimal resultado, String justificativa) {
            this.indicador = indicador;
            this.resultado = resultado;
            this.percentualGlosa = indicador.glosaPara(resultado);
            this.justificativa = justificativa == null || justificativa.isBlank() ? null : justificativa.trim();
        }

        public IndicadorImr getIndicador() { return indicador; }
        public BigDecimal getResultado() { return resultado; }
        public BigDecimal getPercentualGlosa() { return percentualGlosa; }
        public String getJustificativa() { return justificativa; }
    }

    /** Lançamento do desconto de uma multa (processo sancionatório) nesta fatura. */
    @Embeddable
    public static class DescontoMulta {

        @ManyToOne(fetch = FetchType.LAZY, optional = false)
        @JoinColumn(name = "processo_sancionatorio_id")
        private ProcessoSancionatorio processo;

        @Column(nullable = false, precision = 15, scale = 2)
        private BigDecimal valor;

        protected DescontoMulta() {
        }

        DescontoMulta(ProcessoSancionatorio processo, BigDecimal valor) {
            this.processo = processo;
            this.valor = valor;
        }

        public ProcessoSancionatorio getProcesso() { return processo; }
        public BigDecimal getValor() { return valor; }
    }

    /** Contrato ou despesa: sempre um dos dois. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "contrato_id", updatable = false)
    private Contrato contrato;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "despesa_id", updatable = false)
    private DespesaSemContrato despesa;

    /** Mês de referência do serviço (sempre dia 1). */
    @Column(nullable = false)
    private LocalDate competencia;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_documento", nullable = false, length = 20)
    private TipoDocumentoPagamento tipoDocumento;

    @Column(name = "numero_documento", nullable = false, length = 30)
    private String numeroDocumento;

    @Column(name = "data_emissao")
    private LocalDate dataEmissao;

    @Column(name = "valor_documento", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorDocumento;

    @Column(name = "percentual_glosa_imr", nullable = false, precision = 7, scale = 4)
    private BigDecimal percentualGlosaImr = BigDecimal.ZERO;

    @Column(name = "valor_glosa_imr", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorGlosaImr = BigDecimal.ZERO;

    @Column(name = "glosa_adicional", nullable = false, precision = 15, scale = 2)
    private BigDecimal glosaAdicional = BigDecimal.ZERO;

    @Column(name = "motivo_glosa_adicional", length = 1000)
    private String motivoGlosaAdicional;

    @Column(name = "valor_atestado", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorAtestado;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "responsavel_id")
    private Responsavel responsavel;

    /** Login de quem atestou sem estar designado (Administrador ou Direção do Departamento de Contratos). */
    @Column(name = "atestado_por_direcao", length = 100)
    private String atestadoPorDirecao;

    /** Nome e cargo de quem atestou; só na despesa sem contrato. */
    @Column(length = 200)
    private String atestante;

    @Column(name = "data_ateste")
    private LocalDate dataAteste;

    @Column(name = "valor_multas_descontadas", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorMultasDescontadas = BigDecimal.ZERO;

    /** Valor atestado menos as multas descontadas. */
    @Column(name = "valor_a_pagar", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorAPagar = BigDecimal.ZERO;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(schema = "contratos", name = "desconto_multa", joinColumns = @JoinColumn(name = "ateste_id"))
    private List<DescontoMulta> descontosMulta = new ArrayList<>();

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Situacao situacao = Situacao.RASCUNHO;

    @Column(length = 2000)
    private String observacao;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(schema = "contratos", name = "resultado_ateste", joinColumns = @JoinColumn(name = "ateste_id"))
    private List<Resultado> resultados = new ArrayList<>();

    public record Dados(LocalDate competencia, TipoDocumentoPagamento tipoDocumento, String numeroDocumento,
                        LocalDate dataEmissao, BigDecimal valorDocumento, BigDecimal glosaAdicional,
                        String motivoGlosaAdicional, Responsavel responsavel, String atestadoPorDirecao,
                        String atestante, LocalDate dataAteste, String observacao, List<Resultado> resultados,
                        List<DescontoMulta> descontosMulta) {
    }

    protected Ateste() {
    }

    Ateste(Contrato contrato, Dados d, LocalDate hoje) {
        this.contrato = contrato;
        definir(d, hoje);
    }

    Ateste(DespesaSemContrato despesa, Dados d, LocalDate hoje) {
        this.despesa = despesa;
        definir(d, hoje);
    }

    void alterar(Dados d, LocalDate hoje) {
        exigirRascunho();
        definir(d, hoje);
    }

    private void definir(Dados d, LocalDate hoje) {
        BigDecimal adicional = d.glosaAdicional() == null ? BigDecimal.ZERO : d.glosaAdicional();
        if (adicional.signum() > 0 && (d.motivoGlosaAdicional() == null || d.motivoGlosaAdicional().isBlank())) {
            throw new RegraNegocioException("Informe o motivo da glosa adicional.");
        }
        if (d.dataEmissao() != null && d.dataEmissao().isAfter(hoje)) {
            throw new RegraNegocioException("A emissão do documento não pode ser futura.");
        }
        if (d.dataAteste() != null && d.dataAteste().isAfter(hoje)) {
            throw new RegraNegocioException("A data do ateste não pode ser futura.");
        }
        if (d.dataAteste() != null && d.dataEmissao() != null && d.dataAteste().isBefore(d.dataEmissao())) {
            throw new RegraNegocioException("O ateste não pode ser anterior à emissão do documento.");
        }
        if (d.responsavel() != null && !d.responsavel().getContrato().getId().equals(contrato.getId())) {
            throw new RegraNegocioException("Quem atesta precisa ser gestor ou fiscal deste contrato.");
        }
        this.competencia = d.competencia().withDayOfMonth(1);
        this.tipoDocumento = d.tipoDocumento();
        this.numeroDocumento = d.numeroDocumento().trim();
        this.dataEmissao = d.dataEmissao();
        this.valorDocumento = d.valorDocumento();
        this.glosaAdicional = adicional;
        this.motivoGlosaAdicional = adicional.signum() > 0 ? d.motivoGlosaAdicional().trim() : null;
        this.responsavel = d.responsavel();
        this.atestadoPorDirecao = d.responsavel() == null ? d.atestadoPorDirecao() : null;
        this.atestante = despesa == null || d.atestante() == null || d.atestante().isBlank() ? null : d.atestante().trim();
        this.dataAteste = d.dataAteste();
        this.observacao = d.observacao() == null || d.observacao().isBlank() ? null : d.observacao().trim();
        this.resultados.clear();
        this.resultados.addAll(d.resultados());
        this.descontosMulta.clear();
        this.descontosMulta.addAll(d.descontosMulta());
        calcular();
    }

    /** Glosa do IMR = soma dos percentuais das faixas (limitada à glosa máxima do contrato) sobre o valor do documento. */
    private void calcular() {
        BigDecimal soma = resultados.stream().map(Resultado::getPercentualGlosa).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal maximo = contrato == null ? null : contrato.getGlosaMaximaPercentual();
        this.percentualGlosaImr = maximo != null && soma.compareTo(maximo) > 0 ? maximo : soma;
        this.valorGlosaImr = valorDocumento.multiply(percentualGlosaImr).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        this.valorAtestado = valorDocumento.subtract(valorGlosaImr).subtract(glosaAdicional);
        if (valorAtestado.signum() < 0) {
            throw new RegraNegocioException("As glosas (" + Formatos.moeda(valorGlosaImr.add(glosaAdicional))
                    + ") passam do valor do documento (" + Formatos.moeda(valorDocumento) + ").");
        }
        this.valorMultasDescontadas = descontosMulta.stream().map(DescontoMulta::getValor).reduce(BigDecimal.ZERO, BigDecimal::add);
        this.valorAPagar = valorAtestado.subtract(valorMultasDescontadas);
        if (valorAPagar.signum() < 0) {
            throw new RegraNegocioException("As multas descontadas (" + Formatos.moeda(valorMultasDescontadas)
                    + ") passam do valor atestado (" + Formatos.moeda(valorAtestado) + ").");
        }
    }

    /** Fecha o ateste: exige quem atesta (designado na data), a data e o resultado de todos os indicadores ativos. */
    void atestar(List<IndicadorImr> indicadoresAtivos) {
        exigirRascunho();
        boolean semAutor = despesa != null ? atestante == null : responsavel == null && atestadoPorDirecao == null;
        if (semAutor || dataAteste == null) {
            throw new RegraNegocioException("Informe quem atesta e a data do ateste.");
        }
        if (responsavel != null && !responsavel.vigenteEm(dataAteste)) {
            throw new RegraNegocioException(responsavel.getNome() + " não estava designado(a) para o contrato em "
                    + Formatos.data(dataAteste) + ". Escolha o gestor ou fiscal designado na data do ateste.");
        }
        for (IndicadorImr i : indicadoresAtivos) {
            if (resultados.stream().noneMatch(r -> r.getIndicador().getId().equals(i.getId()))) {
                throw new RegraNegocioException("Falta o resultado do indicador \"" + i.getNome() + "\" do IMR.");
            }
        }
        this.situacao = Situacao.ATESTADO;
    }

    void reabrir() {
        if (situacao != Situacao.ATESTADO) {
            throw new RegraNegocioException("Este ateste ainda não foi concluído.");
        }
        this.situacao = Situacao.RASCUNHO;
    }

    void exigirRascunho() {
        if (situacao == Situacao.ATESTADO) {
            throw new RegraNegocioException("Fatura já atestada. Para mudar, peça a reabertura do ateste.");
        }
    }

    public BigDecimal glosaTotal() {
        return valorGlosaImr.add(glosaAdicional);
    }

    public Contrato getContrato() { return contrato; }
    public DespesaSemContrato getDespesa() { return despesa; }
    public String getAtestante() { return atestante; }
    public LocalDate getCompetencia() { return competencia; }
    public TipoDocumentoPagamento getTipoDocumento() { return tipoDocumento; }
    public String getNumeroDocumento() { return numeroDocumento; }
    public LocalDate getDataEmissao() { return dataEmissao; }
    public BigDecimal getValorDocumento() { return valorDocumento; }
    public BigDecimal getPercentualGlosaImr() { return percentualGlosaImr; }
    public BigDecimal getValorGlosaImr() { return valorGlosaImr; }
    public BigDecimal getGlosaAdicional() { return glosaAdicional; }
    public String getMotivoGlosaAdicional() { return motivoGlosaAdicional; }
    public BigDecimal getValorAtestado() { return valorAtestado; }
    public Responsavel getResponsavel() { return responsavel; }
    public String getAtestadoPorDirecao() { return atestadoPorDirecao; }
    public BigDecimal getValorMultasDescontadas() { return valorMultasDescontadas; }
    public BigDecimal getValorAPagar() { return valorAPagar; }
    public List<DescontoMulta> getDescontosMulta() { return List.copyOf(descontosMulta); }
    public LocalDate getDataAteste() { return dataAteste; }
    public Situacao getSituacao() { return situacao; }
    public String getObservacao() { return observacao; }
    public List<Resultado> getResultados() { return List.copyOf(resultados); }
}
