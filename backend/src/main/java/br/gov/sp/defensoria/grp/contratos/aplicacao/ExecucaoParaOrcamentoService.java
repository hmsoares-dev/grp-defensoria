package br.gov.sp.defensoria.grp.contratos.aplicacao;

import br.gov.sp.defensoria.grp.orcamento.ExecucaoDaDespesa;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Entrega ao Orçamento o empenhado, liquidado e pago por dotação, somando os empenhos de contratos (inclusive os
 * assinados a partir de ARP) e de despesas sem contrato.
 */
@Service
@Transactional(readOnly = true)
class ExecucaoParaOrcamentoService implements ExecucaoDaDespesa {

    /** Liquidado (notas de lançamento) e pago (pagamentos) de cada empenho. */
    private static final String POR_EMPENHO = """
            WITH liq AS (SELECT empenho_id, SUM(valor) AS v FROM contratos.nota_lancamento GROUP BY empenho_id),
                 pag AS (SELECT n.empenho_id, SUM(p.valor_pago) AS v
                           FROM contratos.pagamento p
                           JOIN contratos.programacao_desembolso pd ON pd.id = p.programacao_desembolso_id
                           JOIN contratos.nota_lancamento n ON n.id = pd.nota_lancamento_id
                          GROUP BY n.empenho_id)
            """;

    private final NamedParameterJdbcTemplate jdbc;

    ExecucaoParaOrcamentoService(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Map<Long, Totais> totaisPorDotacao(Collection<Long> dotacaoIds) {
        Map<Long, Totais> resultado = new HashMap<>();
        if (dotacaoIds.isEmpty()) {
            return resultado;
        }
        jdbc.query(POR_EMPENHO + """
                SELECT e.dotacao_id, SUM(e.valor) AS empenhado, COALESCE(SUM(liq.v), 0) AS liquidado,
                       COALESCE(SUM(pag.v), 0) AS pago
                  FROM contratos.empenho e
                  LEFT JOIN liq ON liq.empenho_id = e.id
                  LEFT JOIN pag ON pag.empenho_id = e.id
                 WHERE e.dotacao_id IN (:ids)
                 GROUP BY e.dotacao_id
                """, Map.of("ids", dotacaoIds), rs -> {
            resultado.put(rs.getLong(1), new Totais(rs.getBigDecimal(2), rs.getBigDecimal(3), rs.getBigDecimal(4)));
        });
        return resultado;
    }

    @Override
    public List<EmpenhoDaDotacao> empenhosDaDotacao(Long dotacaoId) {
        return jdbc.query(POR_EMPENHO + """
                SELECT e.id, e.ano, e.numero, e.data_emissao, e.valor, COALESCE(liq.v, 0) AS liquidado,
                       COALESCE(pag.v, 0) AS pago, f.nome AS fornecedor,
                       c.id AS contrato_id, c.numero AS contrato_numero, c.ano AS contrato_ano,
                       a.numero AS ata_numero, a.ano AS ata_ano,
                       d.id AS despesa_id, d.processo_administrativo AS despesa_processo
                  FROM contratos.empenho e
                  JOIN contratos.fornecedor f ON f.id = e.fornecedor_id
                  LEFT JOIN liq ON liq.empenho_id = e.id
                  LEFT JOIN pag ON pag.empenho_id = e.id
                  LEFT JOIN contratos.contrato c ON c.id = e.contrato_id
                  LEFT JOIN contratos.ata_contrato ac ON ac.contrato_id = c.id
                  LEFT JOIN contratos.ata_registro_preco a ON a.id = ac.ata_id
                  LEFT JOIN contratos.despesa_sem_contrato d ON d.id = e.despesa_id
                 WHERE e.dotacao_id = :dotacao
                 ORDER BY e.data_emissao, e.ano, e.numero
                """, Map.of("dotacao", dotacaoId), (rs, i) -> {
            Origem origem;
            Long origemId;
            String descricao;
            if (rs.getObject("contrato_id") != null) {
                origemId = rs.getLong("contrato_id");
                descricao = "Contrato %010d/%d".formatted(rs.getInt("contrato_numero"), rs.getInt("contrato_ano"));
                if (rs.getObject("ata_numero") != null) {
                    origem = Origem.ATA;
                    descricao += " (ARP %d/%d)".formatted(rs.getInt("ata_numero"), rs.getInt("ata_ano"));
                } else {
                    origem = Origem.CONTRATO;
                }
            } else {
                origem = Origem.DESPESA;
                origemId = rs.getLong("despesa_id");
                descricao = "Despesa sem contrato · processo " + rs.getString("despesa_processo");
            }
            BigDecimal valor = rs.getBigDecimal("valor");
            return new EmpenhoDaDotacao(rs.getLong("id"), rs.getInt("ano") + "NE" + rs.getString("numero"),
                    rs.getDate("data_emissao").toLocalDate(), origem, origemId, descricao, rs.getString("fornecedor"),
                    valor, rs.getBigDecimal("liquidado"), rs.getBigDecimal("pago"));
        });
    }
}
