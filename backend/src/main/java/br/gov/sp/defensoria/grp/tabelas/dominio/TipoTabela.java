package br.gov.sp.defensoria.grp.tabelas.dominio;

/** Tabelas simples (código opcional + descrição) do módulo Tabelas. */
public enum TipoTabela {
    MODULO("módulo"),
    STATUS("status"),
    TIPO_CONTA("tipo de conta"),
    TIPO_CENTRO_CUSTO("tipo de centro de custo"),
    TIPO_CERTIDAO_FORNECEDOR("tipo de certidão de fornecedor"),
    TIPO_ASSUNTO_CONTATO("tipo de assunto de contato"),
    CATEGORIA_PARCERIA("categoria de parceria"),
    SETOR_PARCERIA("setor de parceria"),
    EVENTO_PAGAMENTO("evento de pagamento"),
    TIPO_DOCUMENTO_PAGAMENTO("tipo de documento de pagamento");

    private final String nome;

    TipoTabela(String nome) {
        this.nome = nome;
    }

    public String nome() {
        return nome;
    }
}
