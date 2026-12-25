package br.gov.sp.defensoria.grp.receita.dominio;

/** Onde conta o estorno, a restituição ou a dedução de receita de ano anterior (opções de RegraSistema). */
public enum EfeitoAnoAnterior {
    ANO_DO_LANCAMENTO,
    ANO_DA_RECEITA,
    NAO_DIMINUI
}
