package br.gov.sp.defensoria.grp.contratos.dominio;

import java.time.LocalDate;

/** Prazo de vigência em dias ou em meses. */
public enum UnidadePrazo {
    DIAS,
    MESES;

    /** Último dia da vigência: um contrato de 12 meses que começa em 01/07 termina em 30/06 do ano seguinte. */
    public LocalDate dataFinal(LocalDate inicio, int prazo) {
        return (this == DIAS ? inicio.plusDays(prazo) : inicio.plusMonths(prazo)).minusDays(1);
    }
}
