package br.gov.sp.defensoria.grp.receita.dominio;

import java.util.Set;

public enum SituacaoArrecadacao {
    REGISTRADA,
    CONFERIDA,
    ESTORNADA,
    /** Excluída por quem tem a tarefa "Exclusão de lançamentos": fora das telas e dos totais, visível só no histórico de exclusões. */
    EXCLUIDA;

    /** As únicas que entram nos totais. Toda soma de receita usa esta lista, para as telas não divergirem. */
    public static final Set<SituacaoArrecadacao> CONTAM_NOS_TOTAIS = Set.of(REGISTRADA, CONFERIDA);
}
