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

/** Item da demanda: o que a Unidade precisa, em quantidade e com o valor estimado. */
@Entity
@Table(schema = "licitacoes", name = "demanda_item")
public class ItemDemanda extends EntidadeAuditavel {

    public record Dados(TipoItem tipo, String codigoCatalogo, String descricao, String unidadeFornecimento,
                        BigDecimal quantidade, BigDecimal valorUnitario) {
    }

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "demanda_id")
    private Demanda demanda;

    @Column(nullable = false)
    private int numero;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TipoItem tipo;

    @Column(name = "codigo_catalogo", length = 100)
    private String codigoCatalogo;

    @Column(nullable = false, length = 2048)
    private String descricao;

    @Column(name = "unidade_fornecimento", nullable = false, length = 255)
    private String unidadeFornecimento;

    @Column(nullable = false, precision = 17, scale = 4)
    private BigDecimal quantidade;

    @Column(name = "valor_unitario", nullable = false, precision = 17, scale = 4)
    private BigDecimal valorUnitario;

    protected ItemDemanda() {
    }

    ItemDemanda(Demanda demanda, int numero) {
        this.demanda = demanda;
        this.numero = numero;
    }

    void alterar(Dados d) {
        String rotulo = "Item " + numero + ": ";
        this.tipo = Textos.exigir(d.tipo(), rotulo + "material ou serviço");
        this.codigoCatalogo = Textos.opcional(d.codigoCatalogo(), 100, rotulo + "o código do catálogo");
        this.descricao = Textos.obrigatorio(d.descricao(), 2048, rotulo + "a descrição");
        this.unidadeFornecimento = Textos.obrigatorio(d.unidadeFornecimento(), 255, rotulo + "a unidade de fornecimento");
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
