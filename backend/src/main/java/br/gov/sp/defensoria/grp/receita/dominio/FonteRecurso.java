package br.gov.sp.defensoria.grp.receita.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.Formula;

/**
 * Fonte de recurso (ex.: 1.760.20 - Recursos de Emolumentos, Taxas e Custas). O código e a descrição são os que valem
 * hoje; os de cada época ficam em {@link NomenclaturaFonte}.
 */
@Entity
@Table(schema = "receita", name = "fonte_recurso")
public class FonteRecurso extends EntidadeAuditavel {

    @Formula("(SELECT n.codigo FROM receita.nomenclatura_fonte n WHERE n.fonte_id = id "
            + "AND n.inicio <= current_date AND (n.fim IS NULL OR n.fim >= current_date))")
    private String codigo;

    @Formula("(SELECT n.descricao FROM receita.nomenclatura_fonte n WHERE n.fonte_id = id "
            + "AND n.inicio <= current_date AND (n.fim IS NULL OR n.fim >= current_date))")
    private String descricao;

    @Column(nullable = false)
    private boolean ativa = true;

    protected FonteRecurso() {
    }

    public FonteRecurso(String codigo, String descricao) {
        this.codigo = codigo;
        this.descricao = descricao;
    }

    /** Só para a resposta da gravação em curso: quem guarda o nome é a {@link NomenclaturaFonte}. */
    public void nomear(String codigo, String descricao) {
        this.codigo = codigo;
        this.descricao = descricao;
    }

    public void setAtiva(boolean ativa) {
        this.ativa = ativa;
    }

    public String getCodigo() {
        return codigo;
    }

    public String getDescricao() {
        return descricao;
    }

    public boolean isAtiva() {
        return ativa;
    }
}
