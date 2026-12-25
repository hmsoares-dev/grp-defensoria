package br.gov.sp.defensoria.grp.licitacoes.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.MetodoCalculo;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.SituacaoItem;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.TipoItem;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Item do processo de contratação: vem de um item do PCA (ou, fora do plano, com justificativa no processo).
 * O preço de referência sai da pesquisa de preços (cotações); o resultado (fornecedor e valor homologado)
 * é registrado no fim e vai ao PNCP.
 */
@Entity
@Table(schema = "licitacoes", name = "processo_item")
public class ItemProcesso extends EntidadeAuditavel {

    /** Mínimo de preços válidos sem justificativa (IN SEGES 65/2021, art. 6º, §5º). */
    public static final int MINIMO_COTACOES = 3;

    public record Dados(Long pcaItemId, TipoItem tipo, String codigoCatalogo, String descricao, String unidadeMedida,
                        BigDecimal quantidade, Integer criterioJulgamento, Integer tipoBeneficio,
                        Boolean orcamentoSigiloso) {
    }

    public record DadosResultado(SituacaoItem situacao, Long fornecedorId, Integer porteFornecedor,
                                 BigDecimal quantidadeHomologada, BigDecimal valorUnitarioHomologado,
                                 LocalDate dataResultado) {
    }

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "processo_id")
    private ProcessoContratacao processo;

    @Column(name = "numero_item", nullable = false)
    private int numeroItem;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pca_item_id")
    private ItemPca itemPca;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TipoItem tipo;

    @Column(name = "codigo_catalogo", length = 20)
    private String codigoCatalogo;

    @Column(nullable = false, length = 2048)
    private String descricao;

    @Column(name = "unidade_medida", nullable = false, length = 30)
    private String unidadeMedida;

    @Column(nullable = false, precision = 17, scale = 4)
    private BigDecimal quantidade;

    @Column(name = "valor_unitario_estimado", precision = 17, scale = 4)
    private BigDecimal valorUnitarioEstimado;

    @Enumerated(EnumType.STRING)
    @Column(name = "metodo_calculo", nullable = false, length = 10)
    private MetodoCalculo metodoCalculo = MetodoCalculo.MEDIANA;

    @Column(name = "justificativa_pesquisa", length = 2000)
    private String justificativaPesquisa;

    @Column(name = "criterio_julgamento", nullable = false)
    private int criterioJulgamento;

    @Column(name = "tipo_beneficio", nullable = false)
    private int tipoBeneficio;

    @Column(name = "orcamento_sigiloso", nullable = false)
    private boolean orcamentoSigiloso;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SituacaoItem situacao = SituacaoItem.EM_ANDAMENTO;

    @Column(name = "fornecedor_id")
    private Long fornecedorId;

    @Column(name = "porte_fornecedor")
    private Integer porteFornecedor;

    @Column(name = "quantidade_homologada", precision = 17, scale = 4)
    private BigDecimal quantidadeHomologada;

    @Column(name = "valor_unitario_homologado", precision = 17, scale = 4)
    private BigDecimal valorUnitarioHomologado;

    @Column(name = "data_resultado")
    private LocalDate dataResultado;

    @Column(name = "pncp_resultado_enviado", nullable = false)
    private boolean pncpResultadoEnviado;

    /** Se o item já está na contratação publicada no PNCP. */
    @Column(name = "pncp_enviado", nullable = false)
    private boolean pncpEnviado;

    /** Se os dados do item mudaram depois de publicados. */
    @Column(name = "pncp_dados_pendentes", nullable = false)
    private boolean pncpDadosPendentes;

    /** Número do resultado no PNCP: sem ele o resultado é incluído; com ele, retificado ou cancelado. */
    @Column(name = "pncp_resultado_sequencial")
    private Integer pncpResultadoSequencial;

    @OneToMany(mappedBy = "item", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("dataCotacao, id")
    private List<Cotacao> cotacoes = new ArrayList<>();

    protected ItemProcesso() {
    }

    public ItemProcesso(ProcessoContratacao processo, int numeroItem, ItemPca itemPca) {
        this.processo = processo;
        this.numeroItem = numeroItem;
        this.itemPca = itemPca;
    }

    public void alterar(Dados d) {
        String rotulo = "Item " + numeroItem + ": ";
        this.tipo = Textos.exigir(d.tipo(), rotulo + "material ou serviço");
        this.codigoCatalogo = Textos.opcional(d.codigoCatalogo(), 20, rotulo + "o código do catálogo");
        this.descricao = Textos.obrigatorio(d.descricao(), 2048, rotulo + "a descrição");
        this.unidadeMedida = Textos.obrigatorio(d.unidadeMedida(), 30, rotulo + "a unidade de medida");
        this.quantidade = Textos.positivo(d.quantidade(), rotulo + "a quantidade");
        this.criterioJulgamento = d.criterioJulgamento() == null ? processo.getCriterioJulgamento() : d.criterioJulgamento();
        this.tipoBeneficio = d.tipoBeneficio() == null ? 4 : d.tipoBeneficio();
        this.orcamentoSigiloso = Boolean.TRUE.equals(d.orcamentoSigiloso());
        if (quantidadeHomologada != null && quantidadeHomologada.compareTo(quantidade) > 0) {
            throw new RegraNegocioException(rotulo + "a quantidade não pode ser menor que a homologada. Altere antes o resultado.");
        }
        recalcular();
        dadosMudaram();
    }

    // ---------- Pesquisa de preços ----------

    public Cotacao incluirCotacao(Cotacao.Dados d, LocalDate hoje) {
        Cotacao c = new Cotacao(this);
        c.alterar(d, hoje);
        cotacoes.add(c);
        recalcular();
        return c;
    }

    public Cotacao cotacao(Long id) {
        return cotacoes.stream().filter(c -> c.getId().equals(id)).findFirst()
                .orElseThrow(() -> new RegraNegocioException("Cotação não encontrada neste item."));
    }

    public void alterarCotacao(Long id, Cotacao.Dados d, LocalDate hoje) {
        cotacao(id).alterar(d, hoje);
        recalcular();
    }

    public void excluirCotacao(Long id) {
        cotacoes.remove(cotacao(id));
        recalcular();
    }

    public void definirCalculo(MetodoCalculo metodo, String justificativa) {
        this.metodoCalculo = Textos.exigir(metodo, "O método de cálculo");
        this.justificativaPesquisa = Textos.opcional(justificativa, 2000, "A justificativa da pesquisa");
        recalcular();
    }

    public List<BigDecimal> precosValidos() {
        return cotacoes.stream().filter(c -> !c.isDescartada()).map(Cotacao::getValorUnitario).sorted().toList();
    }

    /** Preço de referência pelo método escolhido; sem cotações válidas, fica vazio. */
    public void recalcular() {
        BigDecimal antes = valorUnitarioEstimado;
        calcularEstimado();
        if (antes == null ? valorUnitarioEstimado != null
                : valorUnitarioEstimado == null || antes.compareTo(valorUnitarioEstimado) != 0) {
            dadosMudaram();
        }
    }

    private void calcularEstimado() {
        List<BigDecimal> p = precosValidos();
        if (p.isEmpty()) {
            valorUnitarioEstimado = null;
            return;
        }
        valorUnitarioEstimado = switch (metodoCalculo) {
            case MENOR -> p.getFirst();
            case MEDIA -> p.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                    .divide(BigDecimal.valueOf(p.size()), 4, RoundingMode.HALF_UP);
            case MEDIANA -> mediana(p);
        };
    }

    public static BigDecimal mediana(List<BigDecimal> ordenados) {
        List<BigDecimal> p = ordenados.stream().sorted(Comparator.naturalOrder()).toList();
        int n = p.size();
        return n % 2 == 1 ? p.get(n / 2).setScale(4, RoundingMode.HALF_UP)
                : p.get(n / 2 - 1).add(p.get(n / 2)).divide(BigDecimal.TWO, 4, RoundingMode.HALF_UP);
    }

    /** Pendência da pesquisa deste item, ou null se está completa. */
    public String pendenciaPesquisa() {
        int validas = precosValidos().size();
        if (validas == 0) {
            return "Item " + numeroItem + ": falta a pesquisa de preços.";
        }
        if (validas < MINIMO_COTACOES && justificativaPesquisa == null) {
            return "Item " + numeroItem + ": só " + validas + " preço(s) válido(s); com menos de " + MINIMO_COTACOES
                    + ", justifique (IN SEGES 65/2021, art. 6º, §5º).";
        }
        return null;
    }

    public BigDecimal valorTotalEstimado() {
        return valorUnitarioEstimado == null ? null
                : quantidade.multiply(valorUnitarioEstimado).setScale(2, RoundingMode.HALF_UP);
    }

    // ---------- Resultado ----------

    public void registrarResultado(DadosResultado d, LocalDate hoje) {
        SituacaoItem nova = Textos.exigir(d.situacao(), "O resultado do item");
        if (nova == SituacaoItem.HOMOLOGADO) {
            this.fornecedorId = Textos.exigir(d.fornecedorId(), "O fornecedor vencedor");
            this.porteFornecedor = d.porteFornecedor() == null ? 5 : d.porteFornecedor();
            this.quantidadeHomologada = Textos.positivo(d.quantidadeHomologada() == null ? quantidade
                    : d.quantidadeHomologada(), "A quantidade homologada");
            if (quantidadeHomologada.compareTo(quantidade) > 0) {
                throw new RegraNegocioException("Item " + numeroItem + ": a quantidade homologada passa da licitada.");
            }
            this.valorUnitarioHomologado = Textos.naoNegativo(d.valorUnitarioHomologado(), "O valor unitário homologado");
        } else {
            this.fornecedorId = null;
            this.porteFornecedor = null;
            this.quantidadeHomologada = null;
            this.valorUnitarioHomologado = null;
        }
        this.dataResultado = nova == SituacaoItem.EM_ANDAMENTO ? null : Textos.exigir(d.dataResultado(), "A data do resultado");
        if (dataResultado != null && dataResultado.isAfter(hoje)) {
            throw new RegraNegocioException("A data do resultado não pode ser futura.");
        }
        this.situacao = nova;
        this.pncpResultadoEnviado = false;
        if (nova == SituacaoItem.EM_ANDAMENTO) {
            dadosMudaram();
        }
    }

    // ---------- PNCP ----------

    private void dadosMudaram() {
        if (pncpEnviado) {
            pncpDadosPendentes = true;
        }
    }

    /** O PNCP tem o item com os dados atuais. */
    public void dadosEnviados() {
        this.pncpEnviado = true;
        this.pncpDadosPendentes = false;
    }

    public void dadosAlteradosDuranteEnvio() {
        this.pncpDadosPendentes = true;
    }

    public void resultadoEnviado() {
        this.pncpResultadoEnviado = true;
    }

    /**
     * O PNCP guardou um vencedor para o item. Cada item tem um resultado por vez: sem número na resposta, é o que já
     * estava lá ou o primeiro.
     *
     * @param sequencial número que o PNCP deu ao resultado, se veio na resposta
     */
    public void resultadoNoPncp(Integer sequencial) {
        this.pncpResultadoSequencial = sequencial != null ? sequencial
                : pncpResultadoSequencial != null ? pncpResultadoSequencial : Integer.valueOf(1);
    }

    public void resultadoCancelado() {
        this.pncpResultadoSequencial = null;
        this.pncpResultadoEnviado = false;
    }

    /** O PNCP ainda mostra um vencedor que o GRP já desfez. */
    public boolean resultadoACancelar() {
        return pncpResultadoSequencial != null && situacao != SituacaoItem.HOMOLOGADO;
    }

    /** A contratação não está mais no PNCP. */
    public void retiradoDoPncp() {
        this.pncpEnviado = false;
        this.pncpDadosPendentes = false;
        this.pncpResultadoEnviado = false;
        this.pncpResultadoSequencial = null;
    }

    /** Se há algo do item a enviar para uma contratação já publicada. */
    public boolean pendenteNoPncp() {
        return !pncpEnviado || pncpDadosPendentes || resultadoACancelar()
                || situacao != SituacaoItem.EM_ANDAMENTO && !pncpResultadoEnviado;
    }

    public BigDecimal valorTotalHomologado() {
        return valorUnitarioHomologado == null || quantidadeHomologada == null ? null
                : quantidadeHomologada.multiply(valorUnitarioHomologado).setScale(2, RoundingMode.HALF_UP);
    }

    /** Desconto do homologado sobre o estimado, em %. */
    public BigDecimal percentualDesconto() {
        if (valorUnitarioHomologado == null || valorUnitarioEstimado == null || valorUnitarioEstimado.signum() == 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal d = BigDecimal.ONE.subtract(valorUnitarioHomologado.divide(valorUnitarioEstimado, 6, RoundingMode.HALF_UP))
                .multiply(BigDecimal.valueOf(100)).setScale(4, RoundingMode.HALF_UP);
        return d.signum() < 0 ? BigDecimal.ZERO : d;
    }

    public ProcessoContratacao getProcesso() {
        return processo;
    }

    public int getNumeroItem() {
        return numeroItem;
    }

    public ItemPca getItemPca() {
        return itemPca;
    }

    public TipoItem getTipo() {
        return tipo;
    }

    public String getCodigoCatalogo() {
        return codigoCatalogo;
    }

    public String getDescricao() {
        return descricao;
    }

    public String getUnidadeMedida() {
        return unidadeMedida;
    }

    public BigDecimal getQuantidade() {
        return quantidade;
    }

    public BigDecimal getValorUnitarioEstimado() {
        return valorUnitarioEstimado;
    }

    public MetodoCalculo getMetodoCalculo() {
        return metodoCalculo;
    }

    public String getJustificativaPesquisa() {
        return justificativaPesquisa;
    }

    public int getCriterioJulgamento() {
        return criterioJulgamento;
    }

    public int getTipoBeneficio() {
        return tipoBeneficio;
    }

    public boolean isOrcamentoSigiloso() {
        return orcamentoSigiloso;
    }

    public SituacaoItem getSituacao() {
        return situacao;
    }

    public Long getFornecedorId() {
        return fornecedorId;
    }

    public Integer getPorteFornecedor() {
        return porteFornecedor;
    }

    public BigDecimal getQuantidadeHomologada() {
        return quantidadeHomologada;
    }

    public BigDecimal getValorUnitarioHomologado() {
        return valorUnitarioHomologado;
    }

    public LocalDate getDataResultado() {
        return dataResultado;
    }

    public boolean isPncpEnviado() {
        return pncpEnviado;
    }

    public boolean isPncpDadosPendentes() {
        return pncpDadosPendentes;
    }

    public Integer getPncpResultadoSequencial() {
        return pncpResultadoSequencial;
    }

    public boolean isPncpResultadoEnviado() {
        return pncpResultadoEnviado;
    }

    public List<Cotacao> getCotacoes() {
        return cotacoes;
    }
}
