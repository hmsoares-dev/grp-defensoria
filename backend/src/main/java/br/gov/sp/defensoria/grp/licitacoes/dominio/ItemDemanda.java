package br.gov.sp.defensoria.grp.licitacoes.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.TipoItem;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Material ou serviço do DFD: classe (CATMAT) ou grupo (CATSER), PDM, descrição, quantidade e valor estimado.
 * Materiais e serviços têm numeração separada, como no DFD do Compras.gov.br.
 */
@Entity
@Table(schema = "licitacoes", name = "demanda_item")
public class ItemDemanda extends EntidadeAuditavel {

    public static final String UNIDADE_PADRAO = "Unidade";

    public record Dados(TipoItem tipo, Integer categoriaPca, String classificacaoSuperiorCodigo,
                        String classificacaoSuperiorNome, String pdmCodigo, String pdmDescricao, String codigoCatalogo,
                        String descricao, String unidadeFornecimento, BigDecimal quantidade, BigDecimal valorUnitario) {
    }

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "demanda_id")
    private Demanda demanda;

    @Column(nullable = false)
    private int numero;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TipoItem tipo;

    /** Categoria do item do PCA no PNCP. */
    @Column(name = "categoria_pca", nullable = false)
    private int categoriaPca;

    @Column(name = "classificacao_superior_codigo", length = 100)
    private String classificacaoSuperiorCodigo;

    @Column(name = "classificacao_superior_nome", length = 255)
    private String classificacaoSuperiorNome;

    @Column(name = "pdm_codigo", length = 100)
    private String pdmCodigo;

    @Column(name = "pdm_descricao", length = 255)
    private String pdmDescricao;

    @Column(name = "codigo_catalogo", length = 100)
    private String codigoCatalogo;

    @Column(length = 2048)
    private String descricao;

    @Column(name = "unidade_fornecimento", nullable = false, length = 255)
    private String unidadeFornecimento;

    @Column(nullable = false, precision = 17, scale = 4)
    private BigDecimal quantidade;

    @Column(name = "valor_unitario", nullable = false, precision = 17, scale = 4)
    private BigDecimal valorUnitario;

    protected ItemDemanda() {
    }

    ItemDemanda(Demanda demanda, TipoItem tipo, int numero) {
        this.demanda = demanda;
        this.tipo = tipo;
        this.numero = numero;
    }

    void alterar(Dados d) {
        boolean material = tipo == TipoItem.MATERIAL;
        String rotulo = (material ? "Material " : "Serviço ") + numero + ": ";
        this.categoriaPca = d.categoriaPca() == null ? tipo.categoriaPadrao() : d.categoriaPca();
        this.classificacaoSuperiorCodigo = Textos.opcional(d.classificacaoSuperiorCodigo(), 100,
                rotulo + "o código " + (material ? "da classe" : "do grupo"));
        this.classificacaoSuperiorNome = Textos.obrigatorio(d.classificacaoSuperiorNome(), 255,
                rotulo + (material ? "a classe" : "o grupo"));
        this.pdmCodigo = material ? Textos.opcional(d.pdmCodigo(), 100, rotulo + "o código do PDM") : null;
        this.pdmDescricao = material ? Textos.opcional(d.pdmDescricao(), 255, rotulo + "o PDM") : null;
        this.codigoCatalogo = Textos.opcional(d.codigoCatalogo(), 100, rotulo + "o código do catálogo");
        this.descricao = Textos.opcional(d.descricao(), 2048, rotulo + "a descrição");
        String unidade = Textos.opcional(d.unidadeFornecimento(), 255, rotulo + "a unidade de fornecimento");
        this.unidadeFornecimento = unidade == null ? UNIDADE_PADRAO : unidade;
        this.quantidade = Textos.positivo(d.quantidade(), rotulo + "a quantidade");
        this.valorUnitario = Textos.naoNegativo(d.valorUnitario(), rotulo + "o valor unitário estimado");
    }

    public BigDecimal valorTotal() {
        return quantidade.multiply(valorUnitario).setScale(2, RoundingMode.HALF_UP);
    }

    public Demanda getDemanda() {
        return demanda;
    }

    public int getNumero() {
        return numero;
    }

    public TipoItem getTipo() {
        return tipo;
    }

    public int getCategoriaPca() {
        return categoriaPca;
    }

    public String getClassificacaoSuperiorCodigo() {
        return classificacaoSuperiorCodigo;
    }

    public String getClassificacaoSuperiorNome() {
        return classificacaoSuperiorNome;
    }

    public String getPdmCodigo() {
        return pdmCodigo;
    }

    public String getPdmDescricao() {
        return pdmDescricao;
    }

    public String getCodigoCatalogo() {
        return codigoCatalogo;
    }

    public String getDescricao() {
        return descricao;
    }

    public String getUnidadeFornecimento() {
        return unidadeFornecimento;
    }

    public BigDecimal getQuantidade() {
        return quantidade;
    }

    public BigDecimal getValorUnitario() {
        return valorUnitario;
    }
}
