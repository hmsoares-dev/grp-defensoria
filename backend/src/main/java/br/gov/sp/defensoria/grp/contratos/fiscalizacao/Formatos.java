package br.gov.sp.defensoria.grp.contratos.fiscalizacao;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Datas e valores nas mensagens para o usuário. */
final class Formatos {

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final Locale BRASIL = Locale.of("pt", "BR");

    private Formatos() {
    }

    static String data(LocalDate d) {
        return d == null ? "" : d.format(DATA);
    }

    static String moeda(BigDecimal v) {
        return NumberFormat.getCurrencyInstance(BRASIL).format(v).replace('\u00a0', ' ');
    }

    static String percentual(BigDecimal v) {
        return v.stripTrailingZeros().toPlainString().replace('.', ',') + "%";
    }
}
