package br.gov.sp.defensoria.grp.contratos.dominio;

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
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

/** Contrato: dados principais, fornecedores e centros de custo (aba "Contrato" do sistema atual). */
@Entity
@Table(schema = "contratos", name = "contrato")
public class Contrato extends EntidadeAuditavel implements ProcessoFinanceiro {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "unidade_gestora_id")
    private UnidadeGestora unidadeGestora;

    @Column(nullable = false)
    private int numero;

    @Column(nullable = false)
    private short ano;

    @Column(name = "processo_administrativo", nullable = false, length = 30)
    private String processoAdministrativo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private SituacaoContrato situacao;

    @Column(nullable = false, length = 2000)
    private String objeto;

    @Column(length = 2000)
    private String justificativa;

    @Column(name = "natureza_despesa_id")
    private Long naturezaDespesaId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "classificacao_id")
    private ItemApoio classificacao;

    @Column(name = "rateio_centros_custo", nullable = false)
    private boolean rateioCentrosCusto;

    @Enumerated(EnumType.STRING)
    @Column(name = "forma_contratacao", nullable = false, length = 30)
    private FormaContratacao formaContratacao;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "modalidade_id")
    private ItemApoio modalidade;

    @Column(name = "numero_licitacao", length = 30)
    private String numeroLicitacao;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "fundamentacao_id")
    private ItemApoio fundamentacao;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "dispositivo_legal_id")
    private ItemApoio dispositivoLegal;

    @Column(name = "valor_original", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorOriginal;

    @Column(name = "assinado_por", length = 200)
    private String assinadoPor;

    @Column(name = "data_assinatura")
    private LocalDate dataAssinatura;

    @Column(name = "data_publicacao")
    private LocalDate dataPublicacao;

    @Column(name = "data_inicio_vigencia", nullable = false)
    private LocalDate dataInicioVigencia;

    @Column(name = "data_ordem_servico")
    private LocalDate dataOrdemServico;

    @Column(name = "prazo_vigencia", nullable = false)
    private int prazoVigencia;

    @Enumerated(EnumType.STRING)
    @Column(name = "unidade_prazo", nullable = false, length = 10)
    private UnidadePrazo unidadePrazo;

    @Column(name = "data_final", nullable = false)
    private LocalDate dataFinal;

    /** Fim da vigência com as prorrogações dos aditivos. */
    @Column(name = "data_final_atual", nullable = false)
    private LocalDate dataFinalAtual;

    /** Limite da soma das glosas do IMR sobre a fatura, em %; vazio = sem limite. */
    @Column(name = "glosa_maxima_percentual", precision = 7, scale = 4)
    private BigDecimal glosaMaximaPercentual;

    /** O contrato prevê desconto de multa no faturamento. */
    @Column(name = "desconto_multa_faturamento", nullable = false)
    private boolean descontoMultaFaturamento;

    /** Valor original mais acréscimos, menos supressões, mais reajustes. */
    @Column(name = "valor_atual", nullable = false, precision = 15, scale = 2)
    private BigDecimal valorAtual;

    @Column(name = "com_reajuste", nullable = false)
    private boolean comReajuste;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "indice_reajuste_id")
    private ItemApoio indiceReajuste;

    @Column(name = "mes_reajuste")
    private Short mesReajuste;

    @Column(name = "data_reajuste")
    private LocalDate dataReajuste;

    /** Reforma de edifício ou de equipamento: o limite de acréscimo é outro (art. 125 da Lei 14.133/2021). */
    @Column(nullable = false)
    private boolean reforma;

    @Column(name = "com_garantia", nullable = false)
    private boolean comGarantia;

    @Column(name = "garantia_percentual", precision = 5, scale = 2)
    private BigDecimal garantiaPercentual;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "garantia_modalidade_id")
    private ItemApoio garantiaModalidade;

    @Column(name = "garantia_data_recebimento")
    private LocalDate garantiaDataRecebimento;

    /** Até quando vale a apólice, a fiança ou o título; vazio na caução em dinheiro. */
    @Column(name = "garantia_data_validade")
    private LocalDate garantiaDataValidade;

    /** A garantia será (ou foi) devolvida; sem isso, não há data de devolução. */
    @Column(name = "garantia_com_devolucao", nullable = false)
    private boolean garantiaComDevolucao;

    /** Vazia enquanto a garantia não foi devolvida. */
    @Column(name = "garantia_data_devolucao")
    private LocalDate garantiaDataDevolucao;

    @ManyToMany
    @JoinTable(schema = "contratos", name = "contrato_fornecedor",
            joinColumns = @JoinColumn(name = "contrato_id"), inverseJoinColumns = @JoinColumn(name = "fornecedor_id"))
    private Set<Fornecedor> fornecedores = new LinkedHashSet<>();

    @ManyToMany
    @JoinTable(schema = "contratos", name = "contrato_centro_custo",
            joinColumns = @JoinColumn(name = "contrato_id"), inverseJoinColumns = @JoinColumn(name = "centro_custo_id"))
    private Set<ItemApoio> centrosCusto = new LinkedHashSet<>();

    /** Todos os dados da aba "Contrato", já com as referências resolvidas. */
    public record Dados(UnidadeGestora unidadeGestora, int numero, int ano, String processoAdministrativo,
                        SituacaoContrato situacao, String objeto,
                        String justificativa, Long naturezaDespesaId, ItemApoio classificacao,
                        boolean rateioCentrosCusto, FormaContratacao formaContratacao, ItemApoio modalidade,
                        String numeroLicitacao, ItemApoio fundamentacao, ItemApoio dispositivoLegal,
                        BigDecimal valorOriginal, String assinadoPor, LocalDate dataAssinatura,
                        LocalDate dataPublicacao, LocalDate dataInicioVigencia, LocalDate dataOrdemServico,
                        int prazoVigencia, UnidadePrazo unidadePrazo, boolean comReajuste, ItemApoio indiceReajuste,
                        Integer mesReajuste, LocalDate dataReajuste, boolean comGarantia,
                        BigDecimal garantiaPercentual, ItemApoio garantiaModalidade,
                        LocalDate garantiaDataRecebimento, LocalDate garantiaDataValidade,
                        boolean garantiaComDevolucao, LocalDate garantiaDataDevolucao,
                        Collection<Fornecedor> fornecedores, Collection<ItemApoio> centrosCusto, boolean reforma) {
    }

    protected Contrato() {
    }

    public Contrato(Dados d) {
        definir(d);
        atualizarComAditivos(java.util.List.of());
    }

    /** Recalcula vigência e valor atualizados a partir dos aditivos e reajustes. */
    public void atualizarComAditivos(Collection<Aditivo> aditivos) {
        LocalDate fim = dataFinal;
        BigDecimal valor = valorOriginal;
        for (Aditivo a : aditivos) {
            if (a.getDataFinal() != null && a.getDataFinal().isAfter(fim)) {
                fim = a.getDataFinal();
            }
            valor = valor.add(a.getValor());
        }
        if (valor.signum() < 0) {
            throw new RegraNegocioException("As supressões não podem deixar o valor do contrato negativo.");
        }
        this.dataFinalAtual = fim;
        this.valorAtual = valor;
    }

    /** Aditivo e reajuste só em contrato vigente (aguardando ordem de serviço ou em execução). */
    public void exigirVigente() {
        if (!situacao.vigente()) {
            Liberacao.exigir(Trava.CONTRATO_ENCERRADO, "Contrato encerrado ou rescindido não recebe aditivo nem reajuste.");
        }
    }

    @Override
    public void exigirAbertoParaEmpenho() {
        if (!situacao.vigente()) {
            Liberacao.exigir(Trava.CONTRATO_ENCERRADO, "Contrato encerrado ou rescindido não recebe empenho nem reforço.");
        }
    }

    @Override
    public BigDecimal limiteEmpenho() {
        return valorAtual;
    }

    @Override
    public String descricao() {
        return "contrato " + numeroFormatado();
    }

    public void alterar(Dados d) {
        definir(d);
    }

    private void definir(Dados d) {
        if (d.fornecedores() == null || d.fornecedores().isEmpty()) {
            throw new RegraNegocioException("Informe ao menos um fornecedor.");
        }
        if (d.formaContratacao() == FormaContratacao.LICITACAO && d.modalidade() == null) {
            throw new RegraNegocioException("Informe a modalidade da licitação.");
        }
        if (d.dataAssinatura() != null && d.dataPublicacao() != null && d.dataPublicacao().isBefore(d.dataAssinatura())) {
            throw new RegraNegocioException("A data de publicação não pode ser anterior à data de assinatura.");
        }
        if (d.comReajuste() && (d.indiceReajuste() == null || d.mesReajuste() == null)) {
            throw new RegraNegocioException("Contrato com reajuste: informe o índice e o mês de reajuste.");
        }
        if (d.comGarantia() && (d.garantiaPercentual() == null || d.garantiaModalidade() == null)) {
            throw new RegraNegocioException("Contrato com garantia: informe o percentual e a modalidade da garantia.");
        }
        if (d.comGarantia() && d.garantiaComDevolucao() && d.garantiaDataRecebimento() != null && d.garantiaDataDevolucao() != null
                && d.garantiaDataDevolucao().isBefore(d.garantiaDataRecebimento())) {
            throw new RegraNegocioException("A devolução da garantia não pode ser anterior ao recebimento.");
        }
        if (d.comGarantia() && d.garantiaDataRecebimento() != null && d.garantiaDataValidade() != null
                && d.garantiaDataValidade().isBefore(d.garantiaDataRecebimento())) {
            throw new RegraNegocioException("A validade da garantia não pode ser anterior ao recebimento.");
        }
        if (d.rateioCentrosCusto() && (d.centrosCusto() == null || d.centrosCusto().size() < 2)) {
            throw new RegraNegocioException("Para ratear entre centros de custo, informe ao menos dois centros de custo.");
        }
        this.unidadeGestora = d.unidadeGestora();
        this.numero = d.numero();
        this.ano = (short) d.ano();
        this.processoAdministrativo = ProcessoAdministrativo.exigirValido(d.processoAdministrativo());
        this.situacao = d.situacao();
        this.objeto = d.objeto().trim();
        this.justificativa = Fornecedor.vazioComoNulo(d.justificativa());
        this.naturezaDespesaId = d.naturezaDespesaId();
        this.classificacao = tipo(d.classificacao(), TipoItemApoio.CLASSIFICACAO);
        this.rateioCentrosCusto = d.rateioCentrosCusto();
        this.formaContratacao = d.formaContratacao();
        this.modalidade = tipo(d.modalidade(), TipoItemApoio.MODALIDADE);
        this.numeroLicitacao = Fornecedor.vazioComoNulo(d.numeroLicitacao());
        this.fundamentacao = tipo(d.fundamentacao(), TipoItemApoio.FUNDAMENTACAO);
        this.dispositivoLegal = tipo(d.dispositivoLegal(), TipoItemApoio.DISPOSITIVO_LEGAL);
        this.valorOriginal = d.valorOriginal();
        this.assinadoPor = Fornecedor.vazioComoNulo(d.assinadoPor());
        this.dataAssinatura = d.dataAssinatura();
        this.dataPublicacao = d.dataPublicacao();
        this.dataInicioVigencia = d.dataInicioVigencia();
        this.dataOrdemServico = d.dataOrdemServico();
        this.prazoVigencia = d.prazoVigencia();
        this.unidadePrazo = d.unidadePrazo();
        this.dataFinal = d.unidadePrazo().dataFinal(d.dataInicioVigencia(), d.prazoVigencia());
        this.comReajuste = d.comReajuste();
        this.indiceReajuste = d.comReajuste() ? tipo(d.indiceReajuste(), TipoItemApoio.INDICE_REAJUSTE) : null;
        this.mesReajuste = d.comReajuste() ? d.mesReajuste().shortValue() : null;
        this.dataReajuste = d.comReajuste() ? d.dataReajuste() : null;
        this.reforma = d.reforma();
        this.comGarantia = d.comGarantia();
        this.garantiaPercentual = d.comGarantia() ? d.garantiaPercentual() : null;
        this.garantiaModalidade = d.comGarantia() ? tipo(d.garantiaModalidade(), TipoItemApoio.MODALIDADE_GARANTIA) : null;
        this.garantiaDataRecebimento = d.comGarantia() ? d.garantiaDataRecebimento() : null;
        this.garantiaDataValidade = d.comGarantia() ? d.garantiaDataValidade() : null;
        this.garantiaComDevolucao = d.comGarantia() && d.garantiaComDevolucao();
        this.garantiaDataDevolucao = garantiaComDevolucao ? d.garantiaDataDevolucao() : null;
        this.fornecedores.clear();
        this.fornecedores.addAll(d.fornecedores());
        this.centrosCusto.clear();
        if (d.centrosCusto() != null) {
            d.centrosCusto().forEach(c -> c.exigirTipo(TipoItemApoio.CENTRO_CUSTO));
            this.centrosCusto.addAll(d.centrosCusto());
        }
    }

    private static ItemApoio tipo(ItemApoio item, TipoItemApoio esperado) {
        return item == null ? null : item.exigirTipo(esperado);
    }

    /** Dias que faltam para o fim da vigência (negativo se já venceu). */
    public long diasParaVencimento(LocalDate hoje) {
        return ChronoUnit.DAYS.between(hoje, dataFinalAtual);
    }

    /** Número no formato do sistema atual: 0000000012/2024. */
    public String numeroFormatado() {
        return "%010d/%d".formatted(numero, ano);
    }

    @Override
    public UnidadeGestora getUnidadeGestora() { return unidadeGestora; }
    public int getNumero() { return numero; }
    public short getAno() { return ano; }
    @Override
    public String getProcessoAdministrativo() { return processoAdministrativo; }
    public SituacaoContrato getSituacao() { return situacao; }
    public String getObjeto() { return objeto; }
    public String getJustificativa() { return justificativa; }
    public Long getNaturezaDespesaId() { return naturezaDespesaId; }
    public ItemApoio getClassificacao() { return classificacao; }
    public boolean isRateioCentrosCusto() { return rateioCentrosCusto; }
    public FormaContratacao getFormaContratacao() { return formaContratacao; }
    public ItemApoio getModalidade() { return modalidade; }
    public String getNumeroLicitacao() { return numeroLicitacao; }
    public ItemApoio getFundamentacao() { return fundamentacao; }
    public ItemApoio getDispositivoLegal() { return dispositivoLegal; }
    public BigDecimal getValorOriginal() { return valorOriginal; }
    public BigDecimal getGlosaMaximaPercentual() { return glosaMaximaPercentual; }
    public boolean isDescontoMultaFaturamento() { return descontoMultaFaturamento; }

    public void definirDescontoMultaFaturamento(boolean previsto) {
        this.descontoMultaFaturamento = previsto;
    }

    public void definirGlosaMaxima(BigDecimal percentual) {
        if (percentual != null && (percentual.signum() <= 0 || percentual.compareTo(BigDecimal.valueOf(100)) > 0)) {
            throw new RegraNegocioException("A glosa máxima deve ficar entre 0 e 100%.");
        }
        this.glosaMaximaPercentual = percentual;
    }
    public String getAssinadoPor() { return assinadoPor; }
    public LocalDate getDataAssinatura() { return dataAssinatura; }
    public LocalDate getDataPublicacao() { return dataPublicacao; }
    public LocalDate getDataInicioVigencia() { return dataInicioVigencia; }
    public LocalDate getDataOrdemServico() { return dataOrdemServico; }
    public int getPrazoVigencia() { return prazoVigencia; }
    public UnidadePrazo getUnidadePrazo() { return unidadePrazo; }
    public LocalDate getDataFinal() { return dataFinal; }
    public LocalDate getDataFinalAtual() { return dataFinalAtual; }
    public BigDecimal getValorAtual() { return valorAtual; }
    public boolean isComReajuste() { return comReajuste; }
    public ItemApoio getIndiceReajuste() { return indiceReajuste; }
    public Short getMesReajuste() { return mesReajuste; }
    public LocalDate getDataReajuste() { return dataReajuste; }
    public boolean isReforma() { return reforma; }
    public boolean isComGarantia() { return comGarantia; }
    public BigDecimal getGarantiaPercentual() { return garantiaPercentual; }
    public ItemApoio getGarantiaModalidade() { return garantiaModalidade; }
    public LocalDate getGarantiaDataRecebimento() { return garantiaDataRecebimento; }
    public LocalDate getGarantiaDataValidade() { return garantiaDataValidade; }
    public boolean isGarantiaComDevolucao() { return garantiaComDevolucao; }
    public LocalDate getGarantiaDataDevolucao() { return garantiaDataDevolucao; }
    @Override
    public Set<Fornecedor> getFornecedores() { return fornecedores; }
    public Set<ItemApoio> getCentrosCusto() { return centrosCusto; }
}
