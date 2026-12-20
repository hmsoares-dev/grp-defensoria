package br.gov.sp.defensoria.grp.imoveis.dominio;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import java.math.BigDecimal;

/** Limpeza e checagem dos valores digitados. */
final class Textos {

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
            throw new RegraNegocioException("Informe " + campo.toLowerCase() + ".");
        }
        return t;
    }

    static <T> T exigir(T v, String campo) {
        if (v == null) {
            throw new RegraNegocioException("Informe " + campo.toLowerCase() + ".");
        }
        return v;
    }

    static Short quantidade(Integer v, String campo) {
        if (v == null) {
            return null;
        }
        if (v < 0 || v > 9999) {
            throw new RegraNegocioException(campo + " deve ficar entre 0 e 9999.");
        }
        return v.shortValue();
    }

    static BigDecimal naoNegativo(BigDecimal v, String campo) {
        if (v != null && v.signum() < 0) {
            throw new RegraNegocioException(campo + " não pode ser negativo.");
        }
        return v;
    }
}
