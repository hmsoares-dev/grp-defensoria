package br.gov.sp.defensoria.grp.licitacoes.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** Como a Unidade Gestora aparece no PNCP: CNPJ do órgão e código da unidade compradora. */
@Entity
@Table(schema = "licitacoes", name = "unidade_pncp")
public class UnidadePncp extends EntidadeAuditavel {

    @Column(name = "unidade_gestora_id", nullable = false, updatable = false)
    private Long unidadeGestoraId;

    /** Nulo quando só o código da unidade (UASG) é conhecido; sem o CNPJ nada é enviado. */
    @Column(name = "cnpj_orgao", length = 14)
    private String cnpjOrgao;

    @Column(name = "codigo_unidade", nullable = false, length = 20)
    private String codigoUnidade;

    protected UnidadePncp() {
    }

    public UnidadePncp(Long unidadeGestoraId) {
        this.unidadeGestoraId = unidadeGestoraId;
    }

    public void alterar(String cnpj, String codigoUnidade) {
        String c = Textos.digitos(Textos.obrigatorio(cnpj, 18, "O CNPJ do órgão"));
        if (c.length() != 14) {
            throw new RegraNegocioException("O CNPJ do órgão tem 14 dígitos.");
        }
        this.cnpjOrgao = c;
        this.codigoUnidade = Textos.obrigatorio(codigoUnidade, 20, "O código da unidade no PNCP (UASG)");
    }

    public Long getUnidadeGestoraId() {
        return unidadeGestoraId;
    }

    public String getCnpjOrgao() {
        return cnpjOrgao;
    }

    public String getCodigoUnidade() {
        return codigoUnidade;
    }
}
