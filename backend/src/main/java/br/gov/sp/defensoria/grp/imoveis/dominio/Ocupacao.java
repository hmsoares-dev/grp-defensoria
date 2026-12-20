package br.gov.sp.defensoria.grp.imoveis.dominio;

/** Como a Defensoria ocupa o imóvel. */
public enum Ocupacao {
    PROPRIO("Próprio"), CEDIDO("Cedido"), ALUGADO("Alugado");

    private final String descricao;

    Ocupacao(String descricao) {
        this.descricao = descricao;
    }

    public String descricao() {
        return descricao;
    }
}
