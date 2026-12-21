package br.gov.sp.defensoria.grp.imoveis.dominio;

/** Tabelas de apoio do módulo de Imóveis (cadastradas no módulo Tabelas). */
public enum TipoApoio {
    REGIONAL("Regionais"),
    CARACTERISTICA("Características do imóvel"),
    CATEGORIA_GASTO("Categorias de gasto"),
    TIPO_DOCUMENTO("Tipos de documento (AVCB, alvarás)"),
    TIPO_SERVICO("Tipos de conta de consumo"),
    TIPO_CONTRATO("Tipos de contrato do imóvel"),
    TIPO_IMOVEL("Tipos de imóvel");

    private final String titulo;

    TipoApoio(String titulo) {
        this.titulo = titulo;
    }

    public String titulo() {
        return titulo;
    }
}
