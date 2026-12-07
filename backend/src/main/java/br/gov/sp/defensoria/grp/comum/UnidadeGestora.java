package br.gov.sp.defensoria.grp.comum;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/** Unidade Gestora (UG) da Defensoria. No MVP: Defensoria Geral, FAJ e EDEPE. */
@Entity
@Table(schema = "comum", name = "unidade_gestora")
public class UnidadeGestora extends EntidadeAuditavel {

    @Column(nullable = false, unique = true, length = 20)
    private String codigo;

    @Column(nullable = false, length = 200)
    private String nome;

    @Column(nullable = false)
    private boolean ativa = true;

    protected UnidadeGestora() {
    }

    public UnidadeGestora(String codigo, String nome) {
        this.codigo = codigo;
        this.nome = nome;
    }

    public String getCodigo() {
        return codigo;
    }

    public String getNome() {
        return nome;
    }

    public boolean isAtiva() {
        return ativa;
    }
}
