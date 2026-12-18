package br.gov.sp.defensoria.grp.contratos.dominio;

/** Status do contrato (mesmas opções do sistema atual). */
public enum SituacaoContrato {
    AGUARDANDO_ORDEM_SERVICO,
    EM_EXECUCAO,
    ENCERRADO,
    ENCERRADO_COM_SANCIONATORIO,
    RESCINDIDO;

    /** Encerrados e rescindidos não geram aviso de vencimento. */
    public boolean vigente() {
        return this == AGUARDANDO_ORDEM_SERVICO || this == EM_EXECUCAO;
    }
}
