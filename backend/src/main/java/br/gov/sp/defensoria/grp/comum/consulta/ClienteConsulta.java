package br.gov.sp.defensoria.grp.comum.consulta;

import java.io.IOException;

/** Consulta a sites públicos (CNPJ e CEP), sem login. */
public interface ClienteConsulta {

    enum Site {
        BRASIL_API, VIA_CEP
    }

    record Resposta(int status, String corpo) {
    }

    /** @throws IOException se o site não respondeu */
    Resposta consultar(Site site, String caminho) throws IOException;
}
