package br.gov.sp.defensoria.grp.contratos.dominio;

import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import java.util.function.ToIntFunction;

/** Até quantos dias antes do vencimento vai cada faixa do aviso. Faixa com o mesmo número da anterior não é usada. */
public record FaixasVencimento(int faixa1, int faixa2, int faixa3, int faixa4) {

    /** @param valor o número de cada regra na data do aviso */
    public static FaixasVencimento deContratos(ToIntFunction<RegraSistema> valor) {
        return new FaixasVencimento(valor.applyAsInt(RegraSistema.CONTRATO_AVISO_VENCIMENTO_1),
                valor.applyAsInt(RegraSistema.CONTRATO_AVISO_VENCIMENTO_2),
                valor.applyAsInt(RegraSistema.CONTRATO_AVISO_VENCIMENTO_3),
                valor.applyAsInt(RegraSistema.CONTRATO_AVISO_VENCIMENTO_4));
    }

    /** Vencimento da garantia do contrato. */
    public static FaixasVencimento deGarantias(ToIntFunction<RegraSistema> valor) {
        return new FaixasVencimento(valor.applyAsInt(RegraSistema.GARANTIA_AVISO_VENCIMENTO_1),
                valor.applyAsInt(RegraSistema.GARANTIA_AVISO_VENCIMENTO_2),
                valor.applyAsInt(RegraSistema.GARANTIA_AVISO_VENCIMENTO_3),
                valor.applyAsInt(RegraSistema.GARANTIA_AVISO_VENCIMENTO_4));
    }

    public static FaixasVencimento deAtas(ToIntFunction<RegraSistema> valor) {
        return new FaixasVencimento(valor.applyAsInt(RegraSistema.ATA_AVISO_VENCIMENTO_1),
                valor.applyAsInt(RegraSistema.ATA_AVISO_VENCIMENTO_2),
                valor.applyAsInt(RegraSistema.ATA_AVISO_VENCIMENTO_3),
                valor.applyAsInt(RegraSistema.ATA_AVISO_VENCIMENTO_4));
    }

    /** O aviso de quem está vigente; null quando ainda falta mais que a última faixa ou não está mais vigente. */
    public AlertaVencimento alerta(boolean vigente, long diasParaVencimento) {
        if (!vigente || diasParaVencimento > faixa4) {
            return null;
        }
        if (diasParaVencimento < 0) {
            return AlertaVencimento.VENCIDO;
        }
        if (diasParaVencimento <= faixa1) {
            return AlertaVencimento.FAIXA_1;
        }
        if (diasParaVencimento <= faixa2) {
            return AlertaVencimento.FAIXA_2;
        }
        return diasParaVencimento <= faixa3 ? AlertaVencimento.FAIXA_3 : AlertaVencimento.FAIXA_4;
    }
}
