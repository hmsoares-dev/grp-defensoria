package br.gov.sp.defensoria.grp.contratos.dominio;

/**
 * Faixas de aviso de vencimento, as mesmas cores da legenda do sistema atual.
 * Só valem para contratos vigentes (aguardando ordem de serviço ou em execução).
 */
public enum AlertaVencimento {
    VENCIDO,
    ATE_30_DIAS,
    DE_31_A_75_DIAS,
    DE_76_A_120_DIAS,
    DE_121_A_150_DIAS;

    public static AlertaVencimento de(SituacaoContrato situacao, long diasParaVencimento) {
        return de(situacao.vigente(), diasParaVencimento);
    }

    /** Faixa de aviso para qualquer vigência (contrato ou Ata de Registro de Preço). */
    public static AlertaVencimento de(boolean vigente, long diasParaVencimento) {
        if (!vigente || diasParaVencimento > 150) {
            return null;
        }
        if (diasParaVencimento < 0) {
            return VENCIDO;
        }
        if (diasParaVencimento <= 30) {
            return ATE_30_DIAS;
        }
        if (diasParaVencimento <= 75) {
            return DE_31_A_75_DIAS;
        }
        return diasParaVencimento <= 120 ? DE_76_A_120_DIAS : DE_121_A_150_DIAS;
    }
}
