package br.gov.sp.defensoria.grp.imoveis.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** Conta de consumo recorrente do imóvel (uma instalação de água ou energia, o condomínio, uma linha telefônica). */
@Entity
@Table(schema = "imoveis", name = "servico")
public class Servico extends EntidadeAuditavel {

    public record Dados(Long tipoServicoId, String fornecedor, String identificador, Long contratoId,
                        Integer diaVencimento, Boolean ativo, String observacao) {
    }

    @Column(name = "imovel_id", nullable = false, updatable = false)
    private Long imovelId;

    @Column(name = "tipo_servico_id", nullable = false)
    private Long tipoServicoId;

    @Column(nullable = false, length = 150)
    private String fornecedor;

    @Column(length = 60)
    private String identificador;

    @Column(name = "contrato_id")
    private Long contratoId;

    @Column(name = "dia_vencimento")
    private Short diaVencimento;

    @Column(nullable = false)
    private boolean ativo = true;

    @Column(length = 1000)
    private String observacao;

    protected Servico() {
    }

    public Servico(Long imovelId) {
        this.imovelId = imovelId;
    }

    public void alterar(Dados d) {
        this.tipoServicoId = Textos.exigir(d.tipoServicoId(), "O tipo de conta");
        this.fornecedor = Textos.obrigatorio(d.fornecedor(), 150, "A concessionária ou fornecedor");
        this.identificador = Textos.opcional(d.identificador(), 60, "O nº da instalação/cliente");
        this.contratoId = d.contratoId();
        if (d.diaVencimento() != null && (d.diaVencimento() < 1 || d.diaVencimento() > 31)) {
            throw new RegraNegocioException("O dia de vencimento deve ficar entre 1 e 31.");
        }
        this.diaVencimento = d.diaVencimento() == null ? null : d.diaVencimento().shortValue();
        this.ativo = d.ativo() == null || d.ativo();
        this.observacao = Textos.opcional(d.observacao(), 1000, "A observação");
    }

    public Long getImovelId() {
        return imovelId;
    }

    public Long getTipoServicoId() {
        return tipoServicoId;
    }

    public String getFornecedor() {
        return fornecedor;
    }

    public String getIdentificador() {
        return identificador;
    }

    public Long getContratoId() {
        return contratoId;
    }

    public Short getDiaVencimento() {
        return diaVencimento;
    }

    public boolean isAtivo() {
        return ativo;
    }

    public String getObservacao() {
        return observacao;
    }
}
