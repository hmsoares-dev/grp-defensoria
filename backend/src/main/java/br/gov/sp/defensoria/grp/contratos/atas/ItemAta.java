package br.gov.sp.defensoria.grp.contratos.atas;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.contratos.dominio.Fornecedor;
import br.gov.sp.defensoria.grp.contratos.dominio.ItemApoio;
import br.gov.sp.defensoria.grp.contratos.dominio.TipoItemApoio;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;

/** Item registrado na ARP (aba "Item Siafisico"): quantidade e preço unitário registrados para um fornecedor. */
@Entity
@Table(schema = "contratos", name = "item_ata")
public class ItemAta extends EntidadeAuditavel {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ata_id", updatable = false)
    private AtaRegistroPreco ata;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fornecedor_id")
    private Fornecedor fornecedor;

    @Column(name = "codigo_siafisico", nullable = false, length = 20)
    private String codigoSiafisico;

    @Column(nullable = false, length = 300)
    private String descricao;

    @Column(nullable = false, length = 4000)
    private String especificacao;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "unidade_fornecimento_id")
    private ItemApoio unidadeFornecimento;

    @Column(length = 200)
    private String marca;

    @Column(nullable = false, precision = 15, scale = 3)
    private BigDecimal quantidade;

    @Column(name = "valor_unitario", nullable = false, precision = 15, scale = 4)
    private BigDecimal valorUnitario;

    public record Dados(Fornecedor fornecedor, String codigoSiafisico, String descricao, String especificacao,
                        ItemApoio unidadeFornecimento, String marca, BigDecimal quantidade, BigDecimal valorUnitario) {
    }

    protected ItemAta() {
    }

    public ItemAta(AtaRegistroPreco ata, Dados d) {
        this.ata = ata;
        alterar(d);
    }

    public void alterar(Dados d) {
        if (!ata.temFornecedor(d.fornecedor())) {
            throw new RegraNegocioException("O fornecedor do item precisa ser um dos fornecedores da ARP.");
        }
        this.fornecedor = d.fornecedor();
        this.codigoSiafisico = d.codigoSiafisico().trim();
        this.descricao = d.descricao().trim();
        this.especificacao = d.especificacao().trim();
        this.unidadeFornecimento = d.unidadeFornecimento().exigirTipo(TipoItemApoio.UNIDADE_FORNECIMENTO);
        this.marca = d.marca() == null || d.marca().isBlank() ? null : d.marca().trim();
        this.quantidade = d.quantidade();
        this.valorUnitario = d.valorUnitario();
    }

    public BigDecimal valorTotal() {
        return quantidade.multiply(valorUnitario).setScale(2, RoundingMode.HALF_UP);
    }

    public AtaRegistroPreco getAta() { return ata; }
    public Fornecedor getFornecedor() { return fornecedor; }
    public String getCodigoSiafisico() { return codigoSiafisico; }
    public String getDescricao() { return descricao; }
    public String getEspecificacao() { return especificacao; }
    public ItemApoio getUnidadeFornecimento() { return unidadeFornecimento; }
    public String getMarca() { return marca; }
    public BigDecimal getQuantidade() { return quantidade; }
    public BigDecimal getValorUnitario() { return valorUnitario; }
}
