package br.gov.sp.defensoria.grp.receita.infra;

import java.time.LocalDate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Põe em fila as operações da Receita que não podem se cruzar, com travas do PostgreSQL (advisory locks) que
 * valem até o fim da transação. Sem isto, uma receita que está sendo gravada entraria num mês que outra pessoa
 * acabou de fechar. Chamar sempre antes de ler a situação dos meses ou da LOA.
 */
@Component
@Transactional(propagation = Propagation.MANDATORY)
public class TravaReceita {

    private static final int EXERCICIO = 4201;
    private static final int LANCAMENTOS_DO_DIA = 4202;

    private final JdbcTemplate jdbc;

    TravaReceita(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Para lançar, estornar, excluir ou prever: várias pessoas ao mesmo tempo, mas nunca durante um fechamento. */
    public void paraGravar(int exercicio) {
        travar("SELECT pg_advisory_xact_lock_shared(?, ?)", EXERCICIO, exercicio);
    }

    /** Para fechar ou reabrir um mês e publicar a LOA: espera as gravações em andamento e segura as próximas. */
    public void paraFechar(int exercicio) {
        travar("SELECT pg_advisory_xact_lock(?, ?)", EXERCICIO, exercicio);
    }

    /** Lançamentos da mesma UG no mesmo dia, um de cada vez: dois envios iguais não passam juntos pela conferência. */
    public void lancamentosDoDia(Long unidadeGestoraId, LocalDate dataCredito) {
        travar("SELECT pg_advisory_xact_lock(?, ?)", LANCAMENTOS_DO_DIA,
                31 * Long.hashCode(unidadeGestoraId) + Long.hashCode(dataCredito.toEpochDay()));
    }

    private void travar(String sql, int assunto, int chave) {
        jdbc.query(sql, rs -> null, assunto, chave);
    }
}
