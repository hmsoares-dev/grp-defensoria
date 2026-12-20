package br.gov.sp.defensoria.grp.frota.dominio;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;

/** Limpeza e checagem de tamanho dos textos digitados. */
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
}
