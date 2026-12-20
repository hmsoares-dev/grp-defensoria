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
import java.time.LocalDate;

/** Corrida de aplicativo de transporte informada no atestado mensal. */
@Entity
@Table(schema = "frota", name = "atestado_corrida")
public class Corrida {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "atestado_id", nullable = false, updatable = false)
    private Atestado atestado;

    @Column(nullable = false)
    private LocalDate data;

    @Column(name = "numero_chamado", length = 30)
    private String numeroChamado;

    @Column(nullable = false, length = 150)
    private String solicitante;

    @Column(length = 150)
    private String passageiro;

    @Column(length = 300)
    private String origem;

    @Column(nullable = false, length = 300)
    private String destino;

    @Column(nullable = false, length = 500)
    private String justificativa;

    @Column(precision = 9, scale = 1)
    private BigDecimal km;

    @Column(precision = 17, scale = 2)
    private BigDecimal valor;

    protected Corrida() {
    }

    public Corrida(Atestado atestado, LocalDate data, String numeroChamado, String solicitante, String passageiro,
                   String origem, String destino, String justificativa, BigDecimal km, BigDecimal valor) {
        atestado.validarItem(data, "corrida");
        if ((km != null && km.signum() < 0) || (valor != null && valor.signum() < 0)) {
            throw new RegraNegocioException("Km e valor da corrida não podem ser negativos.");
        }
        this.atestado = atestado;
        this.data = data;
        this.numeroChamado = Textos.opcional(numeroChamado, 30, "O nº do chamado");
        this.solicitante = Textos.obrigatorio(solicitante, 150, "O solicitante de cada corrida");
        this.passageiro = Textos.opcional(passageiro, 150, "O passageiro");
        this.origem = Textos.opcional(origem, 300, "A origem");
        this.destino = Textos.obrigatorio(destino, 300, "O destino de cada corrida");
        this.justificativa = Textos.obrigatorio(justificativa, 500, "A justificativa de cada corrida");
        this.km = km;
        this.valor = valor;
    }

    public Long getId() {
        return id;
    }

    public LocalDate getData() {
        return data;
    }

    public String getNumeroChamado() {
        return numeroChamado;
    }

    public String getSolicitante() {
        return solicitante;
    }

    public String getPassageiro() {
        return passageiro;
    }

    public String getOrigem() {
        return origem;
    }

    public String getDestino() {
        return destino;
    }

    public String getJustificativa() {
        return justificativa;
    }

    public BigDecimal getKm() {
        return km;
    }

    public BigDecimal getValor() {
        return valor;
    }
}
