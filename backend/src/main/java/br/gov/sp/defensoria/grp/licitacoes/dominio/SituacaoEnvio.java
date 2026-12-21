package br.gov.sp.defensoria.grp.licitacoes.dominio;

/** Andamento de uma chamada ao PNCP. */
public enum SituacaoEnvio {
    /** Gravada antes de sair; ainda sem resposta. */
    ENVIANDO,
    /** O PNCP aceitou (ou alguém conferiu no portal que ele recebeu). */
    CONCLUIDO,
    /** O PNCP recusou, ou a chamada nem saiu do GRP. Pode ser reenviada. */
    RECUSADO,
    /** Não se sabe se o PNCP recebeu: alguém precisa conferir no portal antes de reenviar. */
    INCERTO,
    /** Conferido no portal: o PNCP não recebeu. Pode ser reenviada. */
    NAO_RECEBIDO
}
