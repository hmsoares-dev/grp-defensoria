package br.gov.sp.defensoria.grp.contratos.aplicacao;

import br.gov.sp.defensoria.grp.contratos.ContratosParaImoveis;
import br.gov.sp.defensoria.grp.contratos.ContratosParaObras;
import br.gov.sp.defensoria.grp.contratos.ContratosParaObras.Contrato;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Leitura dos contratos, reajustes e pagamentos para o módulo de Imóveis (SQL direto, sem expor as entidades). */
@Service
@Transactional(readOnly = true)
class ContratosParaImoveisService implements ContratosParaImoveis {

    private final ContratosParaObras contratos;
    private final NamedParameterJdbcTemplate jdbc;

    ContratosParaImoveisService(ContratosParaObras contratos, NamedParameterJdbcTemplate jdbc) {
        this.contratos = contratos;
        this.jdbc = jdbc;
    }

    @Override
    public List<Contrato> contratos(Collection<Long> ids) {
        return contratos.contratos(ids);
    }

    @Override
    public List<Contrato> pesquisar(String texto) {
        return contratos.pesquisar(texto);
    }

    @Override
    public List<Alteracao> alteracoes(Long contratoId) {
        return jdbc.query("""
                SELECT a.id, a.especie, a.nome, t.descricao AS tipo, i.descricao AS indice, a.percentual_indice,
                       a.valor, a.data_assinatura, a.data_inicio_vigencia, a.data_final
                  FROM contratos.aditivo a
                  LEFT JOIN contratos.item_apoio t ON t.id = a.tipo_aditivo_id
                  LEFT JOIN contratos.item_apoio i ON i.id = a.indice_reajuste_id
                 WHERE a.contrato_id = :id
                 ORDER BY COALESCE(a.data_inicio_vigencia, a.data_assinatura) NULLS LAST, a.id
                """, new MapSqlParameterSource("id", contratoId), (rs, n) -> new Alteracao(rs.getLong("id"),
                rs.getString("especie"), rs.getString("nome"), rs.getString("tipo"), rs.getString("indice"),
                rs.getBigDecimal("percentual_indice"), rs.getBigDecimal("valor"), data(rs, "data_assinatura"),
                data(rs, "data_inicio_vigencia"), data(rs, "data_final")));
    }

    @Override
    public List<Reajuste> reajustes(Collection<Long> contratoIds) {
        if (contratoIds.isEmpty()) {
            return List.of();
        }
        return jdbc.query("""
                SELECT c.id, c.com_reajuste, i.descricao AS indice,
                       COALESCE((SELECT max(COALESCE(a.data_inicio_vigencia, a.data_assinatura))
                                   FROM contratos.aditivo a
                                  WHERE a.contrato_id = c.id AND a.especie = 'REAJUSTE'),
                                c.data_inicio_vigencia) AS data_base
                  FROM contratos.contrato c
                  LEFT JOIN contratos.item_apoio i ON i.id = c.indice_reajuste_id
                 WHERE c.id IN (:ids)
                """, new MapSqlParameterSource("ids", contratoIds), (rs, n) -> new Reajuste(rs.getLong("id"),
                rs.getBoolean("com_reajuste"), rs.getString("indice"), data(rs, "data_base")));
    }

    @Override
    public List<PagamentoMes> pagamentos(Collection<Long> contratoIds) {
        if (contratoIds.isEmpty()) {
            return List.of();
        }
        return jdbc.query("""
                SELECT e.contrato_id, EXTRACT(YEAR FROM p.data_pagamento)::int AS ano,
                       EXTRACT(MONTH FROM p.data_pagamento)::int AS mes, sum(p.valor_pago) AS valor
                  FROM contratos.pagamento p
                  JOIN contratos.programacao_desembolso pd ON pd.id = p.programacao_desembolso_id
                  JOIN contratos.nota_lancamento nl ON nl.id = pd.nota_lancamento_id
                  JOIN contratos.empenho e ON e.id = nl.empenho_id
                 WHERE e.contrato_id IN (:ids)
                 GROUP BY 1, 2, 3
                 ORDER BY 1, 2, 3
                """, new MapSqlParameterSource("ids", contratoIds), (rs, n) -> new PagamentoMes(
                rs.getLong("contrato_id"), rs.getInt("ano"), rs.getInt("mes"), rs.getBigDecimal("valor")));
    }

    private static LocalDate data(ResultSet rs, String coluna) throws SQLException {
        Date d = rs.getDate(coluna);
        return d == null ? null : d.toLocalDate();
    }
}
