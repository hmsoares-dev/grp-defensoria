package br.gov.sp.defensoria.grp.imoveis.dominio;

import br.gov.sp.defensoria.grp.comum.NumeroDigitado;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import java.math.BigDecimal;

/** Como se responde uma característica do imóvel. */
public enum TipoResposta {
    SIM_NAO, NUMERO, TEXTO;

    /** Confere e padroniza a resposta digitada; null quando vazia. */
    public String normalizar(String valor, String caracteristica) {
        String v = valor == null || valor.isBlank() ? null : valor.trim();
        if (v == null) {
            return null;
        }
        return switch (this) {
            case SIM_NAO -> {
                String s = v.toUpperCase();
                if (s.equals("SIM") || s.equals("TRUE")) {
                    yield "SIM";
                }
                if (s.equals("NAO") || s.equals("NÃO") || s.equals("FALSE")) {
                    yield "NAO";
                }
                throw new RegraNegocioException("Responda sim ou não em " + caracteristica + ".");
            }
            case NUMERO -> {
                BigDecimal n = NumeroDigitado.ler(v);
                if (n == null || n.signum() < 0) {
                    throw new RegraNegocioException("Informe um número em " + caracteristica + ".");
                }
                yield n.stripTrailingZeros().toPlainString();
            }
            case TEXTO -> {
                if (v.length() > 200) {
                    throw new RegraNegocioException(caracteristica + " tem no máximo 200 caracteres.");
                }
                yield v;
            }
        };
    }
}
