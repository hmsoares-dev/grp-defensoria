package br.gov.sp.defensoria.grp.licitacoes.dominio;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import java.math.BigDecimal;

/** Limpeza e checagem dos valores digitados. */
public final class Textos {

    private Textos() {
    }

    public static String opcional(String v, int max, String campo) {
        String t = v == null || v.isBlank() ? null : v.trim();
        if (t != null && t.length() > max) {
            throw new RegraNegocioException(campo + " tem no máximo " + max + " caracteres.");
        }
        return t;
    }

    public static String obrigatorio(String v, int max, String campo) {
        String t = opcional(v, max, campo);
        if (t == null) {
            throw new RegraNegocioException("Informe " + primeiraMinuscula(campo) + ".");
        }
        return t;
    }

    public static <T> T exigir(T v, String campo) {
        if (v == null) {
            throw new RegraNegocioException("Informe " + primeiraMinuscula(campo) + ".");
        }
        return v;
    }

    public static BigDecimal positivo(BigDecimal v, String campo) {
        exigir(v, campo);
        if (v.signum() <= 0) {
            throw new RegraNegocioException(campo + " deve ser maior que zero.");
        }
        return v;
    }

    public static BigDecimal naoNegativo(BigDecimal v, String campo) {
        exigir(v, campo);
        if (v.signum() < 0) {
            throw new RegraNegocioException(campo + " não pode ser negativo.");
        }
        return v;
    }

    /** Só dígitos (CNPJ, CPF, códigos). */
    public static String digitos(String v) {
        return v == null ? null : v.replaceAll("\\D", "");
    }

    /** CNPJ (também o alfanumérico) ou CPF sem pontuação, em maiúsculas. */
    public static String documento(String v) {
        return v == null ? null : v.replaceAll("[^0-9A-Za-z]", "").toUpperCase();
    }

    private static String primeiraMinuscula(String s) {
        return s.isEmpty() ? s : Character.toLowerCase(s.charAt(0)) + s.substring(1);
    }
}
