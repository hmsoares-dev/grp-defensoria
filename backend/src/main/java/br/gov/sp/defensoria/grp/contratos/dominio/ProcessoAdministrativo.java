package br.gov.sp.defensoria.grp.contratos.dominio;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import java.util.regex.Pattern;

/** Número do processo administrativo: ano com 4 dígitos, barra e número com 7 dígitos (2026/0014587). */
public final class ProcessoAdministrativo {

    public static final String PADRAO = "^\\d{4}/\\d{7}$";
    private static final Pattern FORMATO = Pattern.compile(PADRAO);

    private ProcessoAdministrativo() {
    }

    public static String exigirValido(String processo) {
        String p = processo == null ? "" : processo.trim();
        if (!FORMATO.matcher(p).matches()) {
            throw new RegraNegocioException("O processo administrativo deve estar no formato AAAA/NNNNNNN (ex.: 2026/0014587).");
        }
        return p;
    }
}
