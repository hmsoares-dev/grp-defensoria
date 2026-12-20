package br.gov.sp.defensoria.grp.obras.dominio;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/** Local da obra: o Audesp pede município, descrição, latitude e longitude de cada um. */
@Entity
@Table(schema = "obras", name = "endereco")
public class EnderecoObra {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "obra_id")
    private Obra obra;

    @Column(nullable = false)
    private short ordem;

    @Column(name = "municipio_audesp", nullable = false)
    private int municipioAudesp;

    @Column(name = "municipio_nome", length = 100)
    private String municipioNome;

    @Column(nullable = false, length = 300)
    private String descricao;

    @Column(nullable = false, precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(nullable = false, precision = 9, scale = 6)
    private BigDecimal longitude;

    protected EnderecoObra() {
    }

    EnderecoObra(Obra obra, int ordem, int municipioAudesp, String municipioNome, String descricao,
                 BigDecimal latitude, BigDecimal longitude) {
        this.obra = obra;
        this.ordem = (short) ordem;
        this.municipioAudesp = municipioAudesp;
        this.municipioNome = municipioNome;
        this.descricao = descricao;
        this.latitude = latitude;
        this.longitude = longitude;
    }

    public Long getId() {
        return id;
    }

    public int getOrdem() {
        return ordem;
    }

    public int getMunicipioAudesp() {
        return municipioAudesp;
    }

    public String getMunicipioNome() {
        return municipioNome;
    }

    public String getDescricao() {
        return descricao;
    }

    public BigDecimal getLatitude() {
        return latitude;
    }

    public BigDecimal getLongitude() {
        return longitude;
    }
}
