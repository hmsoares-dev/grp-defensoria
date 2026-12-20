package br.gov.sp.defensoria.grp.obras.dominio;

/** Documentos da Nova Fase IV do Audesp que o GRP gera para cada obra. */
public enum DocumentoAudesp {
    /** Contrato (Ajuste), com categoria 7 Obras ou 9 Serviços de Engenharia. */
    AJUSTE("ajuste"),
    /** Dados Adicionais de Obras e Serviços de Engenharia, enviado depois do contrato. */
    DADOS_ADICIONAIS("dados-adicionais"),
    /** Atualização Semestral de Obras (referência AAAA-06 ou AAAA-12). */
    ATUALIZACAO_SEMESTRAL("atualizacao-semestral"),
    /** Empenho de Contrato (referência: id do empenho no GRP). */
    EMPENHO("empenho"),
    /** Termo de Contrato (só termo aditivo; referência: id do aditivo no módulo Contratos). */
    TERMO_ADITIVO("termo-aditivo"),
    /** Planilha orçamentária contratada para o FARO (planilha Excel, não JSON; obras acima de R$ 2 milhões). */
    FARO("faro");

    private final String arquivo;

    DocumentoAudesp(String arquivo) {
        this.arquivo = arquivo;
    }

    /** Parte do nome do arquivo .json. */
    public String arquivo() {
        return arquivo;
    }
}
