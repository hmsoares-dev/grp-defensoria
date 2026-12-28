package br.gov.sp.defensoria.grp.contratos.dominio;

/**
 * Aviso de vencimento de contratos, garantias e Atas de Registro de Preço: uma cor por faixa, da mais próxima do vencimento
 * (FAIXA_1) para a mais distante (FAIXA_4). Os dias de cada faixa são regras do sistema ({@link FaixasVencimento}).
 */
public enum AlertaVencimento {
    VENCIDO,
    FAIXA_1,
    FAIXA_2,
    FAIXA_3,
    FAIXA_4
}
