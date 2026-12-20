package br.gov.sp.defensoria.grp.comum.acesso;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/** Usuário do GRP (login do AD) com os perfis que recebeu. Inativo não acessa nada. */
@Entity
@Table(schema = "comum", name = "usuario")
public class Usuario extends EntidadeAuditavel {

    @Column(nullable = false, length = 100, updatable = false)
    private String login;

    @Column(nullable = false, length = 150)
    private String nome;

    @Column(nullable = false)
    private boolean ativo = true;

    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(schema = "comum", name = "usuario_perfil",
            joinColumns = @JoinColumn(name = "usuario_id"), inverseJoinColumns = @JoinColumn(name = "perfil_id"))
    private Set<Perfil> perfis = new HashSet<>();

    protected Usuario() {
    }

    Usuario(String login) {
        this.login = login.strip().toLowerCase();
    }

    void definir(String nome, boolean ativo, Collection<Perfil> perfis) {
        this.nome = nome.strip();
        this.ativo = ativo;
        this.perfis.clear();
        this.perfis.addAll(perfis);
    }

    public String getLogin() {
        return login;
    }

    public String getNome() {
        return nome;
    }

    public boolean isAtivo() {
        return ativo;
    }

    public Set<Perfil> getPerfis() {
        return Set.copyOf(perfis);
    }
}
