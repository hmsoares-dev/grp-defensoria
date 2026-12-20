package br.gov.sp.defensoria.grp.obras.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * O que o Audesp pede do termo aditivo ("Termo de Contrato") e não fica no cadastro do aditivo (módulo Contratos):
 * o número de controle do termo no PNCP, o número do termo e se ele altera o fornecedor ou o valor unitário.
 */
@Entity
@Table(schema = "obras", name = "termo_aditivo")
public class TermoAditivoAudesp extends EntidadeAuditavel {

    @Column(name = "obra_id", nullable = false, updatable = false)
    private Long obraId;

    @Column(name = "aditivo_id", nullable = false, unique = true, updatable = false)
    private Long aditivoId;

    @Column(name = "codigo_termo_audesp", length = 30)
    private String codigoTermoAudesp;

    @Column(name = "numero_termo", length = 50)
    private String numeroTermo;

    @Column(name = "altera_fornecedor", nullable = false)
    private boolean alteraFornecedor;

    @Column(name = "altera_valor_unitario", nullable = false)
    private boolean alteraValorUnitario;

    @Column(name = "fundamento_legal", length = 500)
    private String fundamentoLegal;

    protected TermoAditivoAudesp() {
    }

    public TermoAditivoAudesp(Long obraId, Long aditivoId) {
        this.obraId = obraId;
        this.aditivoId = aditivoId;
    }

    private static String texto(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }

    public void alterar(String codigoTermo, String numeroTermo, boolean alteraFornecedor, boolean alteraValorUnitario,
                        String fundamentoLegal) {
        String cod = texto(codigoTermo);
        String num = texto(numeroTermo);
        String fund = texto(fundamentoLegal);
        if (cod != null && cod.length() > 30) {
            throw new RegraNegocioException("O código do termo aditivo no Audesp/PNCP tem no máximo 30 caracteres.");
        }
        if (num != null && num.length() > 50) {
            throw new RegraNegocioException("O número do termo aditivo tem no máximo 50 caracteres.");
        }
        if (fund != null && fund.length() > 500) {
            throw new RegraNegocioException("O fundamento legal tem no máximo 500 caracteres.");
        }
        this.codigoTermoAudesp = cod;
        this.numeroTermo = num;
        this.alteraFornecedor = alteraFornecedor;
        this.alteraValorUnitario = alteraValorUnitario;
        this.fundamentoLegal = fund;
    }

    public Long getObraId() {
        return obraId;
    }

    public Long getAditivoId() {
        return aditivoId;
    }

    public String getCodigoTermoAudesp() {
        return codigoTermoAudesp;
    }

    public String getNumeroTermo() {
        return numeroTermo;
    }

    public boolean isAlteraFornecedor() {
        return alteraFornecedor;
    }

    public boolean isAlteraValorUnitario() {
        return alteraValorUnitario;
    }

    public String getFundamentoLegal() {
        return fundamentoLegal;
    }
}
