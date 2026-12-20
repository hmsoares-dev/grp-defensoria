package br.gov.sp.defensoria.grp.obras.dominio;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** Licença ambiental da obra (o Audesp só pergunta se existe; os dados ficam para controle interno). */
@Entity
@Table(schema = "obras", name = "licenca_ambiental")
public class LicencaAmbiental {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "obra_id")
    private Obra obra;

    @Column(nullable = false, length = 100)
    private String tipo;

    @Column(nullable = false, length = 50)
    private String numero;

    @Column(name = "data_emissao", nullable = false)
    private LocalDate dataEmissao;

    @Column(name = "data_validade")
    private LocalDate dataValidade;

    protected LicencaAmbiental() {
    }

    LicencaAmbiental(Obra obra, String tipo, String numero, LocalDate dataEmissao, LocalDate dataValidade) {
        this.obra = obra;
        this.tipo = tipo;
        this.numero = numero;
        this.dataEmissao = dataEmissao;
        this.dataValidade = dataValidade;
    }

    public Long getId() {
        return id;
    }

    public String getTipo() {
        return tipo;
    }

    public String getNumero() {
        return numero;
    }

    public LocalDate getDataEmissao() {
        return dataEmissao;
    }

    public LocalDate getDataValidade() {
        return dataValidade;
    }
}
