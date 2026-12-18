package br.gov.sp.defensoria.grp.receita.dominio;

public enum SituacaoArrecadacao {
    REGISTRADA,
    CONFERIDA,
    ESTORNADA,
    /** Excluída pelo Administrador: fora das telas e dos totais, visível só no histórico de exclusões. */
    EXCLUIDA
}
