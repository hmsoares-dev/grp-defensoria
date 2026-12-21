package br.gov.sp.defensoria.grp.contratos.aplicacao;

import br.gov.sp.defensoria.grp.contratos.ContratosParaLicitacoes;
import br.gov.sp.defensoria.grp.contratos.ContratosParaObras.Pessoa;
import java.sql.Array;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Leitura de fornecedores, contratos e atas para o módulo de Licitações (SQL direto, sem expor as entidades). */
@Service
@Transactional(readOnly = true)
class ContratosParaLicitacoesService implements ContratosParaLicitacoes {

    private final NamedParameterJdbcTemplate jdbc;

    ContratosParaLicitacoesService(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Map<Long, Pessoa> fornecedores(Collection<Long> ids) {
        Map<Long, Pessoa> m = new HashMap<>();
        if (ids.isEmpty()) {
            return m;
        }
        jdbc.query("SELECT id, tipo_pessoa, documento, nome FROM contratos.fornecedor WHERE id IN (:ids)",
                new MapSqlParameterSource("ids", ids), rs -> {
                    m.put(rs.getLong("id"), new Pessoa(rs.getString("tipo_pessoa"), rs.getString("documento"),
                            rs.getString("nome")));
                });
        return m;
    }

    @Override
    public List<Instrumento> instrumentosDoProcesso(String processoAdministrativo) {
        return jdbc.query("""
                SELECT 'CONTRATO' AS tipo, c.id, c.numero || '/' || c.ano AS numero_ano, c.situacao, c.objeto,
                       c.valor_atual AS valor, c.data_final_atual AS data_final,
                       ARRAY(SELECT f.nome FROM contratos.contrato_fornecedor cf
                               JOIN contratos.fornecedor f ON f.id = cf.fornecedor_id
                              WHERE cf.contrato_id = c.id ORDER BY f.nome) AS fornecedores
                  FROM contratos.contrato c
                 WHERE c.processo_administrativo = :processo
                UNION ALL
                SELECT 'ATA', a.id, a.numero || '/' || a.ano, a.situacao, a.objeto,
                       (SELECT sum(i.quantidade * i.valor_unitario) FROM contratos.item_ata i WHERE i.ata_id = a.id),
                       a.data_final,
                       ARRAY(SELECT f.nome FROM contratos.ata_fornecedor af
                               JOIN contratos.fornecedor f ON f.id = af.fornecedor_id
                              WHERE af.ata_id = a.id ORDER BY f.nome)
                  FROM contratos.ata_registro_preco a
                 WHERE a.processo_administrativo = :processo
                 ORDER BY 1, 2
                """, new MapSqlParameterSource("processo", processoAdministrativo), (rs, n) -> new Instrumento(
                rs.getString("tipo"), rs.getLong("id"), rs.getString("numero_ano"), rs.getString("situacao"),
                rs.getString("objeto"), rs.getBigDecimal("valor"), data(rs, "data_final"), nomes(rs.getArray("fornecedores"))));
    }

    private static java.time.LocalDate data(ResultSet rs, String coluna) throws SQLException {
        Date d = rs.getDate(coluna);
        return d == null ? null : d.toLocalDate();
    }

    private static List<String> nomes(Array a) throws SQLException {
        return a == null ? List.of() : Arrays.stream((Object[]) a.getArray()).map(String::valueOf).toList();
    }
}
