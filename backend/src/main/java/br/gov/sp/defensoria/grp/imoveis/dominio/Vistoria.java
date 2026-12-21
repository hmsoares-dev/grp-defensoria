package br.gov.sp.defensoria.grp.imoveis.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** Vistoria do imóvel (entrada, periódica, extraordinária ou de saída). */
@Entity
@Table(schema = "imoveis", name = "vistoria")
public class Vistoria extends EntidadeAuditavel {

    public enum Tipo { ENTRADA, PERIODICA, EXTRAORDINARIA, SAIDA }

    public enum Resultado { SEM_PENDENCIAS, COM_PENDENCIAS }

    public record Dados(LocalDate dataVistoria, Tipo tipo, String responsavel, Resultado resultado,
                        String descricao, String pendencias, LocalDate proximaVistoria) {
    }

    @Column(name = "imovel_id", nullable = false, updatable = false)
    private Long imovelId;

    @Column(name = "data_vistoria", nullable = false)
    private LocalDate dataVistoria;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Tipo tipo;

    @Column(nullable = false, length = 200)
    private String responsavel;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Resultado resultado;

    @Column(length = 4000)
    private String descricao;

    @Column(length = 4000)
    private String pendencias;

    @Column(name = "proxima_vistoria")
    private LocalDate proximaVistoria;

    protected Vistoria() {
    }

    public Vistoria(Long imovelId) {
        this.imovelId = imovelId;
    }

    public void alterar(Dados d, LocalDate hoje) {
        this.dataVistoria = Textos.exigir(d.dataVistoria(), "A data da vistoria");
        if (dataVistoria.isAfter(hoje)) {
            throw new RegraNegocioException("A data da vistoria não pode ser futura.");
        }
        this.tipo = Textos.exigir(d.tipo(), "O tipo de vistoria");
        this.responsavel = Textos.obrigatorio(d.responsavel(), 200, "O responsável pela vistoria");
        this.resultado = Textos.exigir(d.resultado(), "O resultado");
        this.descricao = Textos.opcional(d.descricao(), 4000, "A descrição");
        this.pendencias = Textos.opcional(d.pendencias(), 4000, "As pendências");
        if (resultado == Resultado.COM_PENDENCIAS && pendencias == null) {
            throw new RegraNegocioException("Descreva as pendências encontradas.");
        }
        if (resultado == Resultado.SEM_PENDENCIAS) {
            this.pendencias = null;
        }
        this.proximaVistoria = d.proximaVistoria();
        if (proximaVistoria != null && !proximaVistoria.isAfter(dataVistoria)) {
            throw new RegraNegocioException("A próxima vistoria deve ser depois desta.");
        }
    }

    public Long getImovelId() {
        return imovelId;
    }

    public LocalDate getDataVistoria() {
        return dataVistoria;
    }

    public Tipo getTipo() {
        return tipo;
    }

    public String getResponsavel() {
        return responsavel;
    }

    public Resultado getResultado() {
        return resultado;
    }

    public String getDescricao() {
        return descricao;
    }

    public String getPendencias() {
        return pendencias;
    }

    public LocalDate getProximaVistoria() {
        return proximaVistoria;
    }
}
