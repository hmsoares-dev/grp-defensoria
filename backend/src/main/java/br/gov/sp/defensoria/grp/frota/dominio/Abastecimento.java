package br.gov.sp.defensoria.grp.frota.dominio;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Abastecimento com o cartão combustível informado no atestado quinzenal. */
@Entity
@Table(schema = "frota", name = "atestado_abastecimento")
public class Abastecimento {

    public enum Combustivel { GASOLINA, ETANOL, DIESEL }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "atestado_id", nullable = false, updatable = false)
    private Atestado atestado;

    @Column(nullable = false)
    private LocalDate data;

    @Column(length = 30)
    private String cupom;

    @Column(name = "veiculo_id", nullable = false)
    private Long veiculoId;

    @Column(length = 150)
    private String posto;

    private Integer hodometro;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private Combustivel combustivel;

    @Column(nullable = false, precision = 10, scale = 3)
    private BigDecimal litros;

    @Column(nullable = false, precision = 17, scale = 2)
    private BigDecimal valor;

    protected Abastecimento() {
    }

    public Abastecimento(Atestado atestado, LocalDate data, String cupom, Long veiculoId, String posto,
                         Integer hodometro, Combustivel combustivel, BigDecimal litros, BigDecimal valor) {
        atestado.validarItem(data, "abastecimento");
        if (veiculoId == null) {
            throw new RegraNegocioException("Informe o veículo de cada abastecimento.");
        }
        if (combustivel == null) {
            throw new RegraNegocioException("Informe o combustível de cada abastecimento.");
        }
        if (litros == null || litros.signum() <= 0 || valor == null || valor.signum() <= 0) {
            throw new RegraNegocioException("Informe litros e valor (maiores que zero) de cada abastecimento.");
        }
        if (hodometro != null && hodometro < 0) {
            throw new RegraNegocioException("O hodômetro não pode ser negativo.");
        }
        this.atestado = atestado;
        this.data = data;
        this.cupom = Textos.opcional(cupom, 30, "O cupom");
        this.veiculoId = veiculoId;
        this.posto = Textos.opcional(posto, 150, "O posto");
        this.hodometro = hodometro;
        this.combustivel = combustivel;
        this.litros = litros;
        this.valor = valor;
    }

    public Long getId() {
        return id;
    }

    public LocalDate getData() {
        return data;
    }

    public String getCupom() {
        return cupom;
    }

    public Long getVeiculoId() {
        return veiculoId;
    }

    public String getPosto() {
        return posto;
    }

    public Integer getHodometro() {
        return hodometro;
    }

    public Combustivel getCombustivel() {
        return combustivel;
    }

    public BigDecimal getLitros() {
        return litros;
    }

    public BigDecimal getValor() {
        return valor;
    }
}
