package br.gov.sp.defensoria.grp.equipamentos.dominio;

public enum EspecieAparelho {
    CELULAR("telefone celular"), MODEM("modem");

    private final String nome;

    EspecieAparelho(String nome) {
        this.nome = nome;
    }

    /** Como aparece no meio de uma frase e nos termos. */
    public String nome() {
        return nome;
    }
}
