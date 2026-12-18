package br.gov.sp.defensoria.grp.tabelas.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

/** Item de uma tabela simples (ex.: tipo de conta "Receita", setor de parceria...). */
@Entity
@Table(schema = "tabelas", name = "item_tabela")
public class ItemTabela extends EntidadeAuditavel {

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 40)
    private TipoTabela tipo;

    @Column(length = 30)
    private String codigo;

    @Column(nullable = false, length = 300)
    private String descricao;

    /** Só para STATUS: o módulo (item do tipo MODULO) a que o status pertence. */
    @Column(name = "modulo_id")
    private Long moduloId;

    @Column(nullable = false)
    private boolean ativo = true;

    protected ItemTabela() {
    }

    public ItemTabela(TipoTabela tipo) {
        this.tipo = tipo;
    }

    public void alterar(String codigo, String descricao, Long moduloId, boolean ativo) {
        this.codigo = codigo;
        this.descricao = descricao;
        this.moduloId = moduloId;
        this.ativo = ativo;
    }

    public ItemTabela exigirTipo(TipoTabela esperado) {
        if (tipo != esperado) {
            throw new RegraNegocioException("O item informado não é um(a) " + esperado.nome() + ".");
        }
        return this;
    }

    public TipoTabela getTipo() { return tipo; }
    public String getCodigo() { return codigo; }
    public String getDescricao() { return descricao; }
    public Long getModuloId() { return moduloId; }
    public boolean isAtivo() { return ativo; }
}
