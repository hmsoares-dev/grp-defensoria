package br.gov.sp.defensoria.grp.frota.dominio;

/** Serviços de transporte contratados (e a oficina, para os veículos próprios). */
public enum Servico {
    LOCACAO("Locação de veículos"),
    APLICATIVO("Aplicativo de transporte"),
    COMBUSTIVEL("Cartão combustível"),
    MANUTENCAO("Manutenção de veículos próprios");

    private final String descricao;

    Servico(String descricao) {
        this.descricao = descricao;
    }

    public String descricao() {
        return descricao;
    }
}
