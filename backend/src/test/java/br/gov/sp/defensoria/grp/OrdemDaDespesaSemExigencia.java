package br.gov.sp.defensoria.grp;

import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Para as classes que testam saldos, estornos e exclusões com documentos de anos fictícios, sem o ateste antes da nota:
 * a regra fica em "a liquidação pode vir antes do ateste" durante o teste. A ordem exigida é testada em
 * {@link LimitesEOrdemDaDespesaApiIT}.
 */
final class OrdemDaDespesaSemExigencia {

    private OrdemDaDespesaSemExigencia() {
    }

    static void ligar(JdbcTemplate jdbc) {
        gravar(jdbc, "NAO_EXIGE");
    }

    static void desligar(JdbcTemplate jdbc) {
        gravar(jdbc, "EXIGE");
    }

    private static void gravar(JdbcTemplate jdbc, String valor) {
        jdbc.update("UPDATE comum.regra_vigencia SET valor = ? WHERE regra = 'DESPESA_ATESTE_ANTES_DA_LIQUIDACAO' "
                + "AND fim IS NULL", valor);
    }
}
