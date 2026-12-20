package br.gov.sp.defensoria.grp.imoveis.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** AVCB, CLCB, alvará, habite-se, laudo... com a validade (vazia quando não vence). */
@Entity
@Table(schema = "imoveis", name = "documento")
public class Documento extends EntidadeAuditavel {

    public record Dados(Long tipoDocumentoId, String numero, String orgaoEmissor, LocalDate dataEmissao,
                        LocalDate dataValidade, String observacao) {
    }

    @Column(name = "imovel_id", nullable = false, updatable = false)
    private Long imovelId;

    @Column(name = "tipo_documento_id", nullable = false)
    private Long tipoDocumentoId;

    @Column(length = 50)
    private String numero;

    @Column(name = "orgao_emissor", length = 150)
    private String orgaoEmissor;

    @Column(name = "data_emissao", nullable = false)
    private LocalDate dataEmissao;

    @Column(name = "data_validade")
    private LocalDate dataValidade;

    @Column(length = 2000)
    private String observacao;

    protected Documento() {
    }

    public Documento(Long imovelId) {
        this.imovelId = imovelId;
    }

    public void alterar(Dados d, LocalDate hoje) {
        this.tipoDocumentoId = Textos.exigir(d.tipoDocumentoId(), "O tipo de documento");
        this.numero = Textos.opcional(d.numero(), 50, "O número");
        this.orgaoEmissor = Textos.opcional(d.orgaoEmissor(), 150, "O órgão emissor");
        this.dataEmissao = Textos.exigir(d.dataEmissao(), "A data de emissão");
        if (dataEmissao.isAfter(hoje)) {
            throw new RegraNegocioException("A data de emissão não pode ser futura.");
        }
        this.dataValidade = d.dataValidade();
        if (dataValidade != null && dataValidade.isBefore(dataEmissao)) {
            throw new RegraNegocioException("A validade não pode ser antes da emissão.");
        }
        this.observacao = Textos.opcional(d.observacao(), 2000, "A observação");
    }

    public Long getImovelId() {
        return imovelId;
    }

    public Long getTipoDocumentoId() {
        return tipoDocumentoId;
    }

    public String getNumero() {
        return numero;
    }

    public String getOrgaoEmissor() {
        return orgaoEmissor;
    }

    public LocalDate getDataEmissao() {
        return dataEmissao;
    }

    public LocalDate getDataValidade() {
        return dataValidade;
    }

    public String getObservacao() {
        return observacao;
    }
}
