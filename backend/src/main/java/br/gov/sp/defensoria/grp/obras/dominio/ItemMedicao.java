package br.gov.sp.defensoria.grp.obras.dominio;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/** Quantidade executada de um item da planilha no período da medição. */
@Entity
@Table(schema = "obras", name = "medicao_item")
public class ItemMedicao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "medicao_id", nullable = false, updatable = false)
    private Medicao medicao;

    @Column(name = "item_planilha_id", nullable = false, updatable = false)
    private Long itemPlanilhaId;

    @Column(nullable = false, precision = 17, scale = 2)
    private BigDecimal quantidade;

    protected ItemMedicao() {
    }

    ItemMedicao(Medicao medicao, Long itemPlanilhaId, BigDecimal quantidade) {
        this.medicao = medicao;
        this.itemPlanilhaId = itemPlanilhaId;
        this.quantidade = quantidade;
    }

    public Long getId() {
        return id;
    }

    public Long getItemPlanilhaId() {
        return itemPlanilhaId;
    }

    void setQuantidade(BigDecimal quantidade) {
        this.quantidade = quantidade;
    }

    public BigDecimal getQuantidade() {
        return quantidade;
    }
}
