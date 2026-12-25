package br.gov.sp.defensoria.grp.comum.acesso;

import br.gov.sp.defensoria.grp.comum.EntidadeAuditavel;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.MapKeyEnumerated;
import jakarta.persistence.Table;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

/** Perfil de acesso: o nível que dá em cada módulo ou tarefa do GRP. */
@Entity
@Table(schema = "comum", name = "perfil")
public class Perfil extends EntidadeAuditavel {

    @Column(nullable = false, length = 80)
    private String nome;

    @Column(length = 300)
    private String descricao;

    @Column(length = 40)
    private String codigo;

    @Column(name = "acesso_total", nullable = false)
    private boolean acessoTotal;

    /** Passa por cima das travas do GRP, com justificativa. Só outro Administrador Geral dá ou tira este perfil. */
    @Column(name = "administrador_geral", nullable = false)
    private boolean administradorGeral;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(schema = "comum", name = "perfil_acesso", joinColumns = @JoinColumn(name = "perfil_id"))
    @MapKeyColumn(name = "area", length = 40)
    @MapKeyEnumerated(EnumType.STRING)
    @Column(name = "nivel", nullable = false, length = 20)
    @Enumerated(EnumType.STRING)
    private Map<Area, Nivel> acessos = new HashMap<>();

    protected Perfil() {
    }

    Perfil(String nome, String descricao, String codigo, Map<Area, Nivel> acessos) {
        definir(nome, descricao, codigo, acessos);
    }

    void definir(String nome, String descricao, String codigo, Map<Area, Nivel> acessos) {
        if (acessoTotal) {
            throw new RegraNegocioException("O perfil " + this.nome + " não pode ser alterado: ele tem acesso a tudo.");
        }
        this.nome = nome.strip();
        this.descricao = descricao == null || descricao.isBlank() ? null : descricao.strip();
        this.codigo = codigo == null || codigo.isBlank() ? null : codigo.strip().toUpperCase();
        this.acessos.clear();
        this.acessos.putAll(acessos);
    }

    public String getNome() {
        return nome;
    }

    public String getDescricao() {
        return descricao;
    }

    public String getCodigo() {
        return codigo;
    }

    public boolean isAcessoTotal() {
        return acessoTotal;
    }

    public boolean isAdministradorGeral() {
        return administradorGeral;
    }

    /** Nível em cada módulo ou tarefa. O Administrador tem acesso completo a tudo, inclusive ao que for criado depois. */
    public Map<Area, Nivel> niveis() {
        if (acessoTotal) {
            Map<Area, Nivel> tudo = new EnumMap<>(Area.class);
            for (Area a : Area.values()) {
                tudo.put(a, Nivel.COMPLETO);
            }
            return tudo;
        }
        return Collections.unmodifiableMap(acessos);
    }
}
