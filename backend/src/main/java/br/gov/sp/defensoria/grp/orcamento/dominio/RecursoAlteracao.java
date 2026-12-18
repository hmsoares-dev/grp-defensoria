package br.gov.sp.defensoria.grp.orcamento.dominio;

/** Recurso que cobre o crédito adicional (Lei 4.320/64, art. 43, § 1º). */
public enum RecursoAlteracao {
    SUPERAVIT_FINANCEIRO,
    EXCESSO_ARRECADACAO,
    /** Anulação parcial ou total de dotações: o crédito tem reduções que somam o mesmo que os acréscimos. */
    ANULACAO_DOTACOES,
    OPERACAO_CREDITO
}
