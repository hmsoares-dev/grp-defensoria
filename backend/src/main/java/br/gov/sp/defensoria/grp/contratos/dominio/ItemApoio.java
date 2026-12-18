package br.gov.sp.defensoria.grp.contratos.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/** Item de uma lista de apoio (ex.: modalidade "Pregão Eletrônico", centro de custo "CTI"). */
@Entity
@Table(schema = "contratos", name = "item_apoio")
public class ItemApoio extends EntidadeAuditavel {

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 30)
    private TipoItemApoio tipo;

    @Column(nullable = false, length = 300)
    private String descricao;

    @Column(nullable = false)
    private boolean ativo = true;

    protected ItemApoio() {
    }

    public ItemApoio(TipoItemApoio tipo, String descricao) {
        this.tipo = tipo;
        this.descricao = descricao.trim();
    }

    public void alterar(String descricao, boolean ativo) {
        this.descricao = descricao.trim();
        this.ativo = ativo;
    }

    /** Confere se o item é do tipo esperado (ex.: o "centro de custo" informado é mesmo um centro de custo). */
    public ItemApoio exigirTipo(TipoItemApoio esperado) {
        if (tipo != esperado) {
            throw new RegraNegocioException("O item informado não é um(a) " + esperado.nome() + ".");
        }
        return this;
    }

    public TipoItemApoio getTipo() { return tipo; }
    public String getDescricao() { return descricao; }
    public boolean isAtivo() { return ativo; }
}
