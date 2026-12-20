package br.gov.sp.defensoria.grp.imoveis.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** Obra (do módulo de Obras) feita no imóvel. */
@Entity
@Table(schema = "imoveis", name = "obra_imovel")
public class ObraImovel extends EntidadeAuditavel {

    @Column(name = "imovel_id", nullable = false, updatable = false)
    private Long imovelId;

    @Column(name = "obra_id", nullable = false, updatable = false)
    private Long obraId;

    @Column(length = 1000)
    private String observacao;

    protected ObraImovel() {
    }

    public ObraImovel(Long imovelId, Long obraId, String observacao) {
        this.imovelId = imovelId;
        this.obraId = Textos.exigir(obraId, "A obra");
        this.observacao = Textos.opcional(observacao, 1000, "A observação");
    }

    public Long getImovelId() {
        return imovelId;
    }

    public Long getObraId() {
        return obraId;
    }

    public String getObservacao() {
        return observacao;
    }
}
