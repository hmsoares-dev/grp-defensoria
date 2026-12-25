package br.gov.sp.defensoria.grp.contratos.infra;

import br.gov.sp.defensoria.grp.comum.TravaDeSaldo;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Trava da execução financeira: empenhos, notas, programações e pagamentos de um mesmo contrato (ou despesa sem
 * contrato) são gravados um de cada vez. Cobre o limite do contrato e os saldos de cada passo com uma trava só.
 * Acha o contrato direto no banco, sem carregar os registros, para que o serviço os leia já com a trava.
 */
@Component
@Transactional(propagation = Propagation.MANDATORY)
public class TravaExecucao {

    private static final String ORIGEM = """
            SELECT e.contrato_id, e.despesa_id FROM contratos.empenho e
              LEFT JOIN contratos.nota_lancamento n ON n.empenho_id = e.id
              LEFT JOIN contratos.programacao_desembolso p ON p.nota_lancamento_id = n.id
              LEFT JOIN contratos.pagamento g ON g.programacao_desembolso_id = p.id
             WHERE\s""";

    private final TravaDeSaldo trava;
    private final JdbcTemplate jdbc;

    TravaExecucao(TravaDeSaldo trava, JdbcTemplate jdbc) {
        this.trava = trava;
        this.jdbc = jdbc;
    }

    public void doContrato(Long id) {
        trava.travar("contratos.contrato", id);
    }

    public void daDespesa(Long id) {
        trava.travar("contratos.despesa_sem_contrato", id);
    }

    public void doEmpenho(Long id) {
        daOrigem("e.id = ?", id);
    }

    public void daNota(Long id) {
        daOrigem("n.id = ?", id);
    }

    public void daProgramacao(Long id) {
        daOrigem("p.id = ?", id);
    }

    public void doPagamento(Long id) {
        daOrigem("g.id = ?", id);
    }

    public void doAteste(Long id) {
        travarOrigem("SELECT contrato_id, despesa_id FROM contratos.ateste WHERE id = ?", id);
    }

    private void daOrigem(String filtro, Long id) {
        travarOrigem(ORIGEM + filtro + " LIMIT 1", id);
    }

    /** A consulta devolve contrato e despesa; só um dos dois vem preenchido. */
    private void travarOrigem(String sql, Long id) {
        jdbc.query(sql, (rs, i) -> {
            return new Long[] {rs.getObject(1, Long.class), rs.getObject(2, Long.class)};
        }, id).forEach(origem -> {
            doContrato(origem[0]);
            daDespesa(origem[1]);
        });
    }
}
