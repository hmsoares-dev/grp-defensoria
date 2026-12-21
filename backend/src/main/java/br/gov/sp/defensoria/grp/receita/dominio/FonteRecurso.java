package br.gov.sp.defensoria.grp.receita.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** Fonte de recurso (ex.: 002.001.055 - Taxa extrajudicial do FAJ). */
@Entity
@Table(schema = "receita", name = "fonte_recurso")
public class FonteRecurso extends EntidadeAuditavel {

    @Column(nullable = false, unique = true, length = 30)
    private String codigo;

    @Column(nullable = false, length = 300)
    private String descricao;

    @Column(nullable = false)
    private boolean ativa = true;

    protected FonteRecurso() {
    }

    public FonteRecurso(String codigo, String descricao) {
        this.codigo = codigo;
        this.descricao = descricao;
    }

    public void alterar(String codigo, String descricao, boolean ativa) {
        this.codigo = codigo;
        this.descricao = descricao;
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
