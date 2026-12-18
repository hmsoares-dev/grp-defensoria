package br.gov.sp.defensoria.grp.contratos.atas;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.contratos.dominio.Fornecedor;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Pedido (aba "Consumo"): itens e quantidades pedidos ao fornecedor; baixa o saldo da ARP. */
@Entity
@Table(schema = "contratos", name = "pedido_ata")
public class PedidoAta extends EntidadeAuditavel {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ata_id", updatable = false)
    private AtaRegistroPreco ata;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fornecedor_id", updatable = false)
    private Fornecedor fornecedor;

    @Column(name = "data_pedido", nullable = false)
    private LocalDate dataPedido;

    @Column(name = "nota_empenho", length = 30)
    private String notaEmpenho;

    @Column(length = 2000)
    private String observacao;

    @ElementCollection
    @CollectionTable(schema = "contratos", name = "pedido_ata_item", joinColumns = @JoinColumn(name = "pedido_id"))
    private List<Linha> itens = new ArrayList<>();

    /** Item do pedido: guarda o preço unitário do momento do pedido. */
    @Embeddable
    public static class Linha {

        @ManyToOne(fetch = FetchType.LAZY, optional = false)
        @JoinColumn(name = "item_ata_id")
        private ItemAta item;

        @Column(nullable = false, precision = 15, scale = 3)
        private BigDecimal quantidade;

        @Column(name = "valor_unitario", nullable = false, precision = 15, scale = 4)
        private BigDecimal valorUnitario;

        protected Linha() {
        }

        public Linha(ItemAta item, BigDecimal quantidade) {
            this.item = item;
            this.quantidade = quantidade;
            this.valorUnitario = item.getValorUnitario();
        }

        public BigDecimal valorTotal() {
            return quantidade.multiply(valorUnitario).setScale(2, RoundingMode.HALF_UP);
        }

        public ItemAta getItem() { return item; }
        public BigDecimal getQuantidade() { return quantidade; }
        public BigDecimal getValorUnitario() { return valorUnitario; }
    }

    protected PedidoAta() {
    }

    public PedidoAta(AtaRegistroPreco ata, Fornecedor fornecedor, LocalDate dataPedido, String notaEmpenho,
                     String observacao, List<Linha> itens) {
        this.ata = ata;
        this.fornecedor = fornecedor;
        this.dataPedido = dataPedido;
        this.notaEmpenho = notaEmpenho == null || notaEmpenho.isBlank() ? null : notaEmpenho.trim();
        this.observacao = observacao == null || observacao.isBlank() ? null : observacao.trim();
        this.itens.addAll(itens);
    }

    public BigDecimal valorTotal() {
        return itens.stream().map(Linha::valorTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public AtaRegistroPreco getAta() { return ata; }
    public Fornecedor getFornecedor() { return fornecedor; }
    public LocalDate getDataPedido() { return dataPedido; }
    public String getNotaEmpenho() { return notaEmpenho; }
    public String getObservacao() { return observacao; }
    public List<Linha> getItens() { return itens; }
}
