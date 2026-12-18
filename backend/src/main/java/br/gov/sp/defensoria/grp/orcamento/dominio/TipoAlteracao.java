package br.gov.sp.defensoria.grp.orcamento.dominio;

/** Tipo de alteração do orçamento: créditos adicionais (Lei 4.320/64, art. 41) ou remanejamento (CF, art. 167, VI). */
public enum TipoAlteracao {
    SUPLEMENTAR("crédito suplementar"),
    ESPECIAL("crédito especial"),
    EXTRAORDINARIO("crédito extraordinário"),
    REMANEJAMENTO("remanejamento");

    private final String nome;

    TipoAlteracao(String nome) {
        this.nome = nome;
    }

    public String nome() {
        return nome;
    }

    /** Créditos suplementares e especiais precisam indicar o recurso que os cobre (art. 43). */
    public boolean exigeRecurso() {
        return this == SUPLEMENTAR || this == ESPECIAL;
    }
}
