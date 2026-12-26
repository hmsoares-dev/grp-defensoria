package br.gov.sp.defensoria.grp;

import org.springframework.jdbc.core.JdbcTemplate;

/** Troca o valor de uma regra do sistema só durante um trecho do teste: as outras classes usam o mesmo banco. */
final class RegraDeTeste {

    interface Trecho {
        void executar() throws Exception;
    }

    private RegraDeTeste() {
    }

    static void com(JdbcTemplate jdbc, String regra, String valor, Trecho trecho) throws Exception {
        String antes = jdbc.queryForObject("SELECT valor FROM comum.regra_vigencia WHERE regra = ? AND fim IS NULL",
                String.class, regra);
        gravar(jdbc, regra, valor);
        try {
            trecho.executar();
        } finally {
            gravar(jdbc, regra, antes);
        }
    }

    private static void gravar(JdbcTemplate jdbc, String regra, String valor) {
        jdbc.update("UPDATE comum.regra_vigencia SET valor = ? WHERE regra = ? AND fim IS NULL", valor, regra);
    }
}
