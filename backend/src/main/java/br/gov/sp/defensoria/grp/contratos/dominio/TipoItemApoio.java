package br.gov.sp.defensoria.grp.contratos.dominio;

/** Listas de apoio do contrato, mantidas pelo Gestor/Administrador. */
public enum TipoItemApoio {
    CLASSIFICACAO("classificação da despesa"),
    MODALIDADE("modalidade de licitação"),
    FUNDAMENTACAO("fundamentação"),
    DISPOSITIVO_LEGAL("dispositivo legal"),
    CENTRO_CUSTO("centro de custo"),
    MODALIDADE_GARANTIA("modalidade de garantia"),
    INDICE_REAJUSTE("índice de reajuste"),
    TIPO_ANEXO("tipo de anexo"),
    TIPO_ADITIVO("tipo de aditivo"),
    UNIDADE_FORNECIMENTO("unidade de fornecimento");

    private final String nome;

    TipoItemApoio(String nome) {
        this.nome = nome;
    }

    public String nome() {
        return nome;
    }
}
