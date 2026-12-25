package br.gov.sp.defensoria.grp.contratos.aplicacao;

import br.gov.sp.defensoria.grp.contratos.ContratosParaObras;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Leitura dos contratos e empenhos para o módulo de Obras (SQL direto, sem expor as entidades de Contratos). */
@Service
@Transactional(readOnly = true)
class ContratosParaObrasService implements ContratosParaObras {

    private static final String SELECT_CONTRATO = """
            SELECT c.id, c.unidade_gestora_id, u.codigo AS ug_codigo, u.nome AS ug_nome, u.audesp_municipio,
                   u.audesp_entidade, c.numero, c.ano, c.processo_administrativo, c.situacao, c.objeto,
                   c.forma_contratacao, c.numero_licitacao, c.valor_original, c.valor_atual, c.data_assinatura,
                   c.data_inicio_vigencia, c.data_final, c.data_final_atual, c.natureza_despesa_id
              FROM contratos.contrato c
              JOIN comum.unidade_gestora u ON u.id = c.unidade_gestora_id
            """;

    private final NamedParameterJdbcTemplate jdbc;

    ContratosParaObrasService(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Contrato> contrato(Long id) {
        return contratos(List.of(id)).stream().findFirst();
    }

    @Override
    public List<Contrato> contratos(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return montar(SELECT_CONTRATO + " WHERE c.id IN (:ids) ORDER BY c.ano DESC, c.numero DESC",
                new MapSqlParameterSource("ids", ids));
    }

    @Override
    public List<Contrato> pesquisar(String texto) {
        String t = texto == null ? "" : texto.trim().toLowerCase();
        return montar(SELECT_CONTRATO + """
                 WHERE (:t = '' OR (c.numero || '/' || c.ano) LIKE :like OR lower(c.processo_administrativo) LIKE :like
                        OR lower(c.objeto) LIKE :like
                        OR EXISTS (SELECT 1 FROM contratos.contrato_fornecedor cf
                                     JOIN contratos.fornecedor f ON f.id = cf.fornecedor_id
                                    WHERE cf.contrato_id = c.id
                                      AND (lower(f.nome) LIKE :like OR f.documento LIKE :like)))
                 ORDER BY c.ano DESC, c.numero DESC
                 LIMIT 50
                """, new MapSqlParameterSource("t", t).addValue("like", "%" + t + "%"));
    }

    @Override
    public List<Empenho> empenhos(Long contratoId) {
        return jdbc.query("""
                SELECT e.id, e.ano, e.numero, e.data_emissao, e.dotacao_id,
                       -- valor na emissão, que é o que o documento do TCE-SP informa: sem reforços e anulações
                       e.valor - COALESCE((SELECT SUM(CASE m.tipo WHEN 'REFORCO' THEN m.valor ELSE -m.valor END)
                                             FROM contratos.movimento_execucao m WHERE m.empenho_id = e.id), 0) AS valor,
                       f.tipo_pessoa, f.documento, f.nome
                  FROM contratos.empenho e
                  JOIN contratos.fornecedor f ON f.id = e.fornecedor_id
                 WHERE e.contrato_id = :id
                 ORDER BY e.data_emissao, e.id
                """, new MapSqlParameterSource("id", contratoId), (rs, i) -> new Empenho(rs.getLong("id"),
                rs.getInt("ano"), rs.getString("numero"), data(rs, "data_emissao"), rs.getBigDecimal("valor"),
                rs.getLong("dotacao_id"), new Pessoa(rs.getString("tipo_pessoa"), rs.getString("documento"),
                rs.getString("nome"))));
    }

    @Override
    public List<Aditivo> aditivos(Long contratoId) {
        return jdbc.query("""
                SELECT a.id, a.nome, t.descricao AS tipo, a.valor, a.data_assinatura, a.data_inicio_vigencia,
                       a.data_final, a.observacao
                  FROM contratos.aditivo a
                  LEFT JOIN contratos.item_apoio t ON t.id = a.tipo_aditivo_id
                 WHERE a.contrato_id = :id AND a.especie = 'ADITIVO'
                 ORDER BY a.data_assinatura NULLS LAST, a.id
                """, new MapSqlParameterSource("id", contratoId), (rs, i) -> new Aditivo(rs.getLong("id"),
                rs.getString("nome"), rs.getString("tipo"), rs.getBigDecimal("valor"), data(rs, "data_assinatura"),
                data(rs, "data_inicio_vigencia"), data(rs, "data_final"), rs.getString("observacao")));
    }

    private List<Contrato> montar(String sql, MapSqlParameterSource parametros) {
        List<ResultSetLinha> linhas = jdbc.query(sql, parametros, (rs, i) -> ResultSetLinha.de(rs));
        if (linhas.isEmpty()) {
            return List.of();
        }
        Map<Long, List<Pessoa>> fornecedores = new HashMap<>();
        jdbc.query("""
                SELECT cf.contrato_id, f.tipo_pessoa, f.documento, f.nome
                  FROM contratos.contrato_fornecedor cf
                  JOIN contratos.fornecedor f ON f.id = cf.fornecedor_id
                 WHERE cf.contrato_id IN (:ids)
                 ORDER BY f.nome
                """, new MapSqlParameterSource("ids", linhas.stream().map(ResultSetLinha::id).toList()), rs -> {
            fornecedores.computeIfAbsent(rs.getLong("contrato_id"), k -> new ArrayList<>())
                    .add(new Pessoa(rs.getString("tipo_pessoa"), rs.getString("documento"), rs.getString("nome")));
        });
        return linhas.stream().map(l -> l.contrato(fornecedores.getOrDefault(l.id(), List.of()))).toList();
    }

    private static LocalDate data(ResultSet rs, String coluna) throws SQLException {
        Date d = rs.getDate(coluna);
        return d == null ? null : d.toLocalDate();
    }

    private static Integer inteiro(ResultSet rs, String coluna) throws SQLException {
        int v = rs.getInt(coluna);
        return rs.wasNull() ? null : v;
    }

    private static Long longo(ResultSet rs, String coluna) throws SQLException {
        long v = rs.getLong(coluna);
        return rs.wasNull() ? null : v;
    }

    private record ResultSetLinha(Long id, Long ug, String ugCodigo, String ugNome, Integer municipio,
                                  Integer entidade, int numero, int ano, String processo, String situacao,
                                  String objeto, String forma, String numeroLicitacao, java.math.BigDecimal valorOriginal,
                                  java.math.BigDecimal valorAtual, LocalDate assinatura, LocalDate inicio,
                                  LocalDate fim, LocalDate fimAtual, Long natureza) {

        static ResultSetLinha de(ResultSet rs) throws SQLException {
            return new ResultSetLinha(rs.getLong("id"), rs.getLong("unidade_gestora_id"), rs.getString("ug_codigo"),
                    rs.getString("ug_nome"), inteiro(rs, "audesp_municipio"), inteiro(rs, "audesp_entidade"),
                    rs.getInt("numero"), rs.getInt("ano"), rs.getString("processo_administrativo"),
                    rs.getString("situacao"), rs.getString("objeto"), rs.getString("forma_contratacao"),
                    rs.getString("numero_licitacao"), rs.getBigDecimal("valor_original"),
                    rs.getBigDecimal("valor_atual"), data(rs, "data_assinatura"), data(rs, "data_inicio_vigencia"),
                    data(rs, "data_final"), data(rs, "data_final_atual"), longo(rs, "natureza_despesa_id"));
        }

        Contrato contrato(List<Pessoa> fornecedores) {
            return new Contrato(id, ug, ugCodigo, ugNome, municipio, entidade, numero, ano, processo, situacao, objeto,
                    forma, numeroLicitacao, valorOriginal, valorAtual, assinatura, inicio, fim, fimAtual, natureza,
                    fornecedores);
        }
    }
}
