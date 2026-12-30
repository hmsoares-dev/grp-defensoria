package br.gov.sp.defensoria.grp.equipamentos.dominio;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;

/** Nome do tipo de equipamento e se ele tem IMEI e linha, em um período. */
@Entity
@Table(schema = "equipamentos", name = "vigencia_tipo")
public class VigenciaTipo extends Periodo {

    /** @param plural nome no menu do módulo */
    public record Dados(String nome, String plural, boolean usaImei, boolean usaLinha) {
    }

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tipo_id", nullable = false, updatable = false)
    private TipoEquipamento tipo;

    @Column(nullable = false, length = 60)
    private String nome;

    @Column(nullable = false, length = 60)
    private String plural;

    @Column(name = "usa_imei", nullable = false)
    private boolean usaImei;

    @Column(name = "usa_linha", nullable = false)
    private boolean usaLinha;

    protected VigenciaTipo() {
    }

    VigenciaTipo(TipoEquipamento tipo, Dados d, LocalDate inicio, String motivo) {
        super(inicio, motivo);
        this.tipo = tipo;
        this.nome = Textos.obrigatorio(d.nome(), 60, "O nome");
        this.plural = Textos.obrigatorio(d.plural(), 60, "O nome no menu");
        this.usaImei = d.usaImei();
        this.usaLinha = d.usaLinha();
    }

    @Override
    void copiar(Periodo outro) {
        VigenciaTipo o = (VigenciaTipo) outro;
        this.nome = o.nome;
        this.plural = o.plural;
        this.usaImei = o.usaImei;
        this.usaLinha = o.usaLinha;
    }

    /** Como o nome aparece no meio de uma frase: "telefone celular", mas "TV". */
    public String nomeNaFrase() {
        return nome.length() > 1 && Character.isUpperCase(nome.charAt(1)) ? nome : nome.substring(0, 1).toLowerCase() + nome.substring(1);
    }

    public String getNome() { return nome; }
    public String getPlural() { return plural; }
    public boolean isUsaImei() { return usaImei; }
    public boolean isUsaLinha() { return usaLinha; }
}
