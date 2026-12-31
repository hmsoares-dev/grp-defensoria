package br.gov.sp.defensoria.grp.comum;

import java.util.Locale;

/** Compara o número de uma nota ou fatura. A mesma regra de comum.chave_documento, no banco, e de mesmoNumero, em nota.ts. */
public final class NumeroDocumento {

    private NumeroDocumento() {
    }

    /** "000.123" e "123" são o mesmo documento; "123-1" (número e série) e "1231" não são. */
    public static boolean mesmo(String a, String b) {
        return chave(a).equals(chave(b));
    }

    private static String chave(String numero) {
        return numero == null ? "" : numero.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9/-]", "").replaceFirst("^0+", "");
    }
}
