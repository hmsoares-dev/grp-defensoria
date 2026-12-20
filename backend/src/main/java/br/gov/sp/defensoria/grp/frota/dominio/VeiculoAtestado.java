package br.gov.sp.defensoria.grp.frota.dominio;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/** Veículo locado atestado no mês, com a quilometragem do período. */
@Entity
@Table(schema = "frota", name = "atestado_veiculo")
public class VeiculoAtestado {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "atestado_id", nullable = false, updatable = false)
    private Atestado atestado;

    @Column(name = "veiculo_id", nullable = false)
    private Long veiculoId;

    @Column(name = "km_inicial")
    private Integer kmInicial;

    @Column(name = "km_final")
    private Integer kmFinal;

    @Column(name = "valor_mensal", precision = 17, scale = 2)
    private BigDecimal valorMensal;

    @Column(length = 1000)
    private String observacao;

    protected VeiculoAtestado() {
    }

    public VeiculoAtestado(Atestado atestado, Long veiculoId, Integer kmInicial, Integer kmFinal,
                           BigDecimal valorMensal, String observacao) {
        if ((kmInicial != null && kmInicial < 0) || (kmFinal != null && kmFinal < 0)) {
            throw new RegraNegocioException("A quilometragem não pode ser negativa.");
        }
        if (kmInicial != null && kmFinal != null && kmFinal < kmInicial) {
            throw new RegraNegocioException("A quilometragem final não pode ser menor que a inicial.");
        }
        this.atestado = atestado;
        this.veiculoId = veiculoId;
        this.kmInicial = kmInicial;
        this.kmFinal = kmFinal;
        this.valorMensal = valorMensal;
        this.observacao = Textos.opcional(observacao, 1000, "A observação do veículo");
    }

    public Integer kmRodado() {
        return kmInicial == null || kmFinal == null ? null : kmFinal - kmInicial;
    }

    public Long getId() {
        return id;
    }

    public Long getVeiculoId() {
        return veiculoId;
    }

    public Integer getKmInicial() {
        return kmInicial;
    }

    public Integer getKmFinal() {
        return kmFinal;
    }

    public BigDecimal getValorMensal() {
        return valorMensal;
    }

    public String getObservacao() {
        return observacao;
    }
}
