package br.gov.sp.defensoria.grp.equipamentos.dominio;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/** Limpeza e checagem dos valores digitados. */
final class Textos {

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private Textos() {
    }

    static String opcional(String v, int max, String campo) {
        String t = v == null || v.isBlank() ? null : v.trim();
        if (t != null && t.length() > max) {
            throw new RegraNegocioException(campo + " tem no máximo " + max + " caracteres.");
        }
        return t;
    }

    static String obrigatorio(String v, int max, String campo) {
        String t = opcional(v, max, campo);
        if (t == null) {
            throw new RegraNegocioException("Informe " + campo.substring(0, 1).toLowerCase() + campo.substring(1) + ".");
        }
        return t;
    }

    static LocalDate exigirPassada(LocalDate data, String campo) {
        if (data != null && data.isAfter(LocalDate.now())) {
            throw new RegraNegocioException(campo + " não pode ser futura.");
        }
        return data;
    }

    static String data(LocalDate data) {
        return data == null ? null : data.format(DATA);
    }
}
