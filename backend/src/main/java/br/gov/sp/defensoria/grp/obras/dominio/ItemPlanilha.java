package br.gov.sp.defensoria.grp.obras.dominio;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/**
 * Linha da planilha orçamentária contratada, nas 13 colunas do leiaute do FARO (TCE-SP, V4):
 * fonte, data-base, etapa, sub-etapa, código, descrição, unidade, quantidade, custo unitário e total (sem BDI),
 * BDI (%), preço unitário e total (com BDI).
 */
@Entity
@Table(schema = "obras", name = "planilha_item")
public class ItemPlanilha {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "obra_id", nullable = false, updatable = false)
    private Long obraId;

    @Column(nullable = false)
    private int ordem;

    @Column(nullable = false, length = 20)
    private String fonte;

    @Column(name = "data_base", nullable = false, length = 7)
    private String dataBase;

    @Column(nullable = false, length = 100)
    private String etapa;

    @Column(nullable = false, length = 100)
    private String subetapa;

    @Column(nullable = false, length = 20)
    private String codigo;

    @Column(nullable = false, length = 1000)
    private String descricao;

    @Column(nullable = false, length = 20)
    private String unidade;

    @Column(nullable = false, precision = 17, scale = 2)
    private BigDecimal quantidade;

    @Column(name = "custo_unitario", nullable = false, precision = 17, scale = 2)
    private BigDecimal custoUnitario;

    @Column(name = "custo_total", nullable = false, precision = 17, scale = 2)
    private BigDecimal custoTotal;

    @Column(nullable = false, precision = 7, scale = 2)
    private BigDecimal bdi;

    @Column(name = "preco_unitario", nullable = false, precision = 17, scale = 2)
    private BigDecimal precoUnitario;

    @Column(name = "preco_total", nullable = false, precision = 17, scale = 2)
    private BigDecimal precoTotal;

    protected ItemPlanilha() {
    }

    public ItemPlanilha(Long obraId, int ordem, Linha l) {
        this.obraId = obraId;
        this.ordem = ordem;
        this.fonte = l.fonte();
        this.dataBase = l.dataBase();
        this.etapa = l.etapa();
        this.subetapa = l.subetapa();
        this.codigo = l.codigo();
        this.descricao = l.descricao();
        this.unidade = l.unidade();
        this.quantidade = l.quantidade();
        this.custoUnitario = l.custoUnitario();
        this.custoTotal = l.custoTotal();
        this.bdi = l.bdi();
        this.precoUnitario = l.precoUnitario();
        this.precoTotal = l.precoTotal();
    }

    /** Uma linha lida da planilha (já validada). */
    public record Linha(String fonte, String dataBase, String etapa, String subetapa, String codigo, String descricao,
                        String unidade, BigDecimal quantidade, BigDecimal custoUnitario, BigDecimal custoTotal,
                        BigDecimal bdi, BigDecimal precoUnitario, BigDecimal precoTotal) {
    }

    public Linha linha() {
        return new Linha(fonte, dataBase, etapa, subetapa, codigo, descricao, unidade, quantidade, custoUnitario,
                custoTotal, bdi, precoUnitario, precoTotal);
    }

    public Long getId() {
        return id;
    }

    public Long getObraId() {
        return obraId;
    }

    public int getOrdem() {
        return ordem;
    }
}
