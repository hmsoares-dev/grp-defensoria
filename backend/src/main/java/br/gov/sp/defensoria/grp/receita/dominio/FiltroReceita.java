package br.gov.sp.defensoria.grp.receita.dominio;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.util.HashSet;
import java.util.Set;

/**
 * Filtro de receita: agrupamento nomeado de pares fonte de recurso + natureza de receita
 * (no sistema atual: Tesouro, Arrecadação FAJ e EDEPE).
 */
@Entity
@Table(schema = "receita", name = "filtro_receita")
public class FiltroReceita extends EntidadeAuditavel {

    @Embeddable
    public record Par(@Column(name = "fonte_id", nullable = false) Long fonteId,
                      @Column(name = "natureza_id", nullable = false) Long naturezaId) {
    }

    @Column(nullable = false, unique = true, length = 100)
    private String nome;

    @Column(nullable = false)
    private boolean ativo = true;

    @ElementCollection
    @CollectionTable(schema = "receita", name = "filtro_receita_item", joinColumns = @JoinColumn(name = "filtro_id"))
    private Set<Par> pares = new HashSet<>();

    public void alterar(String nome, boolean ativo, Set<Par> pares) {
        this.nome = nome;
        this.ativo = ativo;
        this.pares.clear();
        this.pares.addAll(pares);
    }

    public String getNome() { return nome; }
    public boolean isAtivo() { return ativo; }
    public Set<Par> getPares() { return pares; }
}
