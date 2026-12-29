package br.gov.sp.defensoria.grp.controleinterno.aplicacao;

import java.time.LocalDate;

/** Como está um prazo que ainda corre. */
public enum SituacaoPrazo {
    VENCIDO, VENCENDO, NO_PRAZO;

    /** Nula quando não há prazo ou ele já não corre.
     *  @param aviso quantos dias antes do fim o prazo passa a aparecer como vencendo */
    public static SituacaoPrazo de(LocalDate prazo, boolean corre, int aviso, LocalDate hoje) {
        if (prazo == null || !corre) {
            return null;
        }
        return prazo.isBefore(hoje) ? VENCIDO : prazo.minusDays(aviso).isAfter(hoje) ? NO_PRAZO : VENCENDO;
    }
}
