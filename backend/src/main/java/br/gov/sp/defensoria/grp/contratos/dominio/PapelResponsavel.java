package br.gov.sp.defensoria.grp.contratos.dominio;

/** Papel do servidor designado para o contrato (Lei 14.133/2021, art. 117; Decreto 11.246/2022). */
public enum PapelResponsavel {
    GESTOR("Gestor"),
    FISCAL_TECNICO("Fiscal técnico"),
    FISCAL_ADMINISTRATIVO("Fiscal administrativo"),
    FISCAL_SETORIAL("Fiscal setorial");

    private final String nome;

    PapelResponsavel(String nome) {
        this.nome = nome;
    }

    public String nome() {
        return nome;
    }

    /** Só pode haver um titular por vez nesses papéis; fiscais setoriais podem ser vários (um por Unidade). */
    public boolean titularUnico() {
        return this != FISCAL_SETORIAL;
    }
}
