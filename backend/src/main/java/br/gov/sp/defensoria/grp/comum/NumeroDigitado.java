package br.gov.sp.defensoria.grp.comum;

import java.math.BigDecimal;
import java.util.regex.Pattern;

/** Número escrito por uma pessoa, na tela ou em planilha. A mesma regra de lerNumero, em formato.ts. */
public final class NumeroDigitado {

    private static final String MILHAR = "[1-9]\\d{0,2}(\\.\\d{3})+";
    private static final Pattern BRASILEIRO = Pattern.compile("-?(" + MILHAR + "(,\\d+)?|\\d+,\\d+)");
    private static final Pattern COM_PONTO = Pattern.compile("-?\\d+(\\.\\d+)?");

    private NumeroDigitado() {
    }

    /**
     * "1.234,56", "1234,56", "1234.56", "R$ 10" e "15%" viram número; "1.500" é mil e quinhentos. Nulo se estiver vazio
     * ou fora do formato, como "12.34,56".
     */
    public static BigDecimal ler(String texto) {
        String t = texto == null ? "" : texto.replaceAll("R\\$|%|[\\s\\u00a0]", "");
        if (BRASILEIRO.matcher(t).matches()) {
            return new BigDecimal(t.replace(".", "").replace(',', '.'));
        }
        return COM_PONTO.matcher(t).matches() ? new BigDecimal(t) : null;
    }
}
