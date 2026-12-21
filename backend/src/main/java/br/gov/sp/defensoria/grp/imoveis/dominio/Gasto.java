package br.gov.sp.defensoria.grp.imoveis.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Gasto de implantação ou adaptação da Unidade (mobiliário, rede, divisórias, placas, sinalização, acessibilidade...). */
@Entity
@Table(schema = "imoveis", name = "gasto")
public class Gasto extends EntidadeAuditavel {

    public record Dados(Long categoriaId, LocalDate dataGasto, String descricao, BigDecimal valor, String fornecedor,
                        String documento, String processo, Long contratoId, String observacao) {
    }

    @Column(name = "imovel_id", nullable = false, updatable = false)
    private Long imovelId;

    @Column(name = "categoria_id", nullable = false)
    private Long categoriaId;

    @Column(name = "data_gasto", nullable = false)
    private LocalDate dataGasto;

    @Column(nullable = false, length = 500)
    private String descricao;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal valor;

    @Column(length = 200)
    private String fornecedor;

    @Column(length = 60)
    private String documento;

    @Column(length = 30)
    private String processo;

    @Column(name = "contrato_id")
    private Long contratoId;

    @Column(length = 1000)
    private String observacao;

    protected Gasto() {
    }

    public Gasto(Long imovelId) {
        this.imovelId = imovelId;
    }

    public void alterar(Dados d, LocalDate hoje) {
        this.categoriaId = Textos.exigir(d.categoriaId(), "A categoria");
        this.dataGasto = Textos.exigir(d.dataGasto(), "A data");
        if (dataGasto.isAfter(hoje)) {
            throw new RegraNegocioException("A data do gasto não pode ser futura.");
        }
        this.descricao = Textos.obrigatorio(d.descricao(), 500, "A descrição");
        BigDecimal v = Textos.exigir(d.valor(), "O valor");
        if (v.signum() <= 0) {
            throw new RegraNegocioException("O valor deve ser maior que zero.");
        }
        this.valor = v;
        this.fornecedor = Textos.opcional(d.fornecedor(), 200, "O fornecedor");
        this.documento = Textos.opcional(d.documento(), 60, "O documento");
        this.processo = Textos.opcional(d.processo(), 30, "O processo");
        this.contratoId = d.contratoId();
        this.observacao = Textos.opcional(d.observacao(), 1000, "A observação");
    }

    public Long getImovelId() {
        return imovelId;
    }

    public Long getCategoriaId() {
        return categoriaId;
    }

    public LocalDate getDataGasto() {
        return dataGasto;
    }

    public String getDescricao() {
        return descricao;
    }

    public BigDecimal getValor() {
        return valor;
    }

    public String getFornecedor() {
        return fornecedor;
    }

    public String getDocumento() {
        return documento;
    }

    public String getProcesso() {
        return processo;
    }

    public Long getContratoId() {
        return contratoId;
    }

    public String getObservacao() {
        return observacao;
    }
}
