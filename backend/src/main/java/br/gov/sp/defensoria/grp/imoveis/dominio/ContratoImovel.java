package br.gov.sp.defensoria.grp.imoveis.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/** Contrato (do módulo Contratos) ligado ao imóvel, com a parte do custo que cabe a ele. */
@Entity
@Table(schema = "imoveis", name = "contrato_imovel")
public class ContratoImovel extends EntidadeAuditavel {

    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    @Column(name = "imovel_id", nullable = false, updatable = false)
    private Long imovelId;

    @Column(name = "contrato_id", nullable = false, updatable = false)
    private Long contratoId;

    @Column(name = "tipo_contrato_id", nullable = false)
    private Long tipoContratoId;

    @Column(name = "percentual_rateio", nullable = false, precision = 5, scale = 2)
    private BigDecimal percentualRateio = CEM;

    @Column(length = 1000)
    private String observacao;

    protected ContratoImovel() {
    }

    public ContratoImovel(Long imovelId, Long contratoId) {
        this.imovelId = imovelId;
        this.contratoId = Textos.exigir(contratoId, "O contrato");
    }

    public void alterar(Long tipoContratoId, BigDecimal percentualRateio, String observacao) {
        this.tipoContratoId = Textos.exigir(tipoContratoId, "O tipo de contrato");
        BigDecimal p = percentualRateio == null ? CEM : percentualRateio;
        if (p.signum() <= 0 || p.compareTo(CEM) > 0) {
            throw new RegraNegocioException("A parte do imóvel no contrato deve ficar entre 0,01% e 100%.");
        }
        this.percentualRateio = p;
        this.observacao = Textos.opcional(observacao, 1000, "A observação");
    }

    public Long getImovelId() {
        return imovelId;
    }

    public Long getContratoId() {
        return contratoId;
    }

    public Long getTipoContratoId() {
        return tipoContratoId;
    }

    public BigDecimal getPercentualRateio() {
        return percentualRateio;
    }

    public String getObservacao() {
        return observacao;
    }
}
