package br.gov.sp.defensoria.grp.comum;

/**
 * Validação de CPF e CNPJ (dígitos verificadores). O CNPJ aceita o formato alfanumérico da Receita Federal:
 * 12 posições com letras ou números e 2 dígitos verificadores numéricos. No cálculo, cada posição vale o
 * código ASCII menos 48 (0-9 valem 0-9, A vale 17, B vale 18...), com os mesmos pesos de antes.
 */
public final class Documento {

    private Documento() {
    }

    public static String somenteDigitos(String s) {
        return s == null ? "" : s.replaceAll("\\D", "");
    }

    /** Só letras (em maiúsculas) e números: "12.ABC.345/01DE-35" vira "12ABC34501DE35". */
    public static String somenteAlfanumericos(String s) {
        return s == null ? "" : s.toUpperCase(java.util.Locale.ROOT).replaceAll("[^A-Z0-9]", "");
    }

    /** CNPJ informado em um cadastro, com ou sem pontuação: devolve só as 14 posições, ou null se não foi informado. */
    public static String exigirCnpj(String cnpj, String rotulo) {
        String c = somenteAlfanumericos(cnpj);
        if (c.isEmpty()) {
            return null;
        }
        if (!cnpjValido(c)) {
            throw new RegraNegocioException(rotulo + " inválido: confira as 14 posições (12 letras ou números e 2 dígitos "
                    + "verificadores).");
        }
        return c;
    }

    public static boolean cpfValido(String cpf) {
        if (!cpf.matches("\\d{11}") || cpf.chars().distinct().count() == 1) {
            return false;
        }
        return digito(cpf, 9, 10) == cpf.charAt(9) - '0' && digito(cpf, 10, 11) == cpf.charAt(10) - '0';
    }

    private static int digito(String s, int tamanho, int pesoInicial) {
        int soma = 0;
        for (int i = 0; i < tamanho; i++) {
            soma += (s.charAt(i) - '0') * (pesoInicial - i);
        }
        int resto = (soma * 10) % 11;
        return resto == 10 ? 0 : resto;
    }

    public static boolean cnpjValido(String cnpj) {
        if (!cnpj.matches("[A-Z0-9]{12}\\d{2}") || cnpj.chars().distinct().count() == 1) {
            return false;
        }
        return digitoCnpj(cnpj, 12) == cnpj.charAt(12) - '0' && digitoCnpj(cnpj, 13) == cnpj.charAt(13) - '0';
    }

    private static int digitoCnpj(String s, int tamanho) {
        int soma = 0;
        int peso = tamanho - 7;
        for (int i = 0; i < tamanho; i++) {
            soma += (s.charAt(i) - '0') * peso;
            peso = peso == 2 ? 9 : peso - 1;
        }
        int resto = soma % 11;
        return resto < 2 ? 0 : 11 - resto;
    }
}
