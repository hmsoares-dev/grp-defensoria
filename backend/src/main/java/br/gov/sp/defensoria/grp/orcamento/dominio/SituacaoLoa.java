package br.gov.sp.defensoria.grp.orcamento.dominio;

public enum SituacaoLoa {
    /** Aceita inclusão, alteração e exclusão de dotações e mudança dos dados da lei. */
    EM_ELABORACAO,
    /** Lei publicada: tudo fica travado. Mudanças posteriores serão créditos adicionais. */
    PUBLICADA
}
