package br.gov.sp.defensoria.grp.receita.dominio;

import java.util.Set;

public enum SituacaoArrecadacao {
    REGISTRADA,
    CONFERIDA,
    /** Estornada por inteiro: o estorno é um lançamento à parte ({@link MovimentoReceita}) que zera o valor. */
    ESTORNADA,
    /** Excluída por quem tem a tarefa "Exclusão de lançamentos": fora das telas e dos totais, visível só no histórico de exclusões. */
    EXCLUIDA;

    /**
     * Entram nos totais com o valor recebido, do qual se tiram os movimentos. Toda soma de receita usa esta lista,
     * para as telas não divergirem. A estornada também entra: o estorno dela é descontado na data do estorno.
     */
    public static final Set<SituacaoArrecadacao> CONTAM_NOS_TOTAIS = Set.of(REGISTRADA, CONFERIDA, ESTORNADA);

    /** Impedem lançar de novo o mesmo documento ou uma receita igual. */
    public static final Set<SituacaoArrecadacao> VALIDAS = Set.of(REGISTRADA, CONFERIDA);
}
