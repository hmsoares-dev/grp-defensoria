package br.gov.sp.defensoria.grp.obras.aplicacao;

import br.gov.sp.defensoria.grp.obras.ObrasParaImoveis;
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

/** Leitura das obras para o módulo de Imóveis (SQL direto, sem expor as entidades de Obras). */
@Service
@Transactional(readOnly = true)
class ObrasParaImoveisService implements ObrasParaImoveis {

    private static final String SELECT = """
            SELECT o.id, o.nome, o.contrato_id, o.data_inicio_obra,
                   (SELECT s.codigo FROM obras.situacao s WHERE s.obra_id = o.id
                     ORDER BY s.data_situacao DESC, s.id DESC LIMIT 1) AS situacao,
                   (SELECT s.descricao FROM obras.situacao s WHERE s.obra_id = o.id
                     ORDER BY s.data_situacao DESC, s.id DESC LIMIT 1) AS situacao_nome,
                   (SELECT r.data_recebimento FROM obras.recebimento r WHERE r.obra_id = o.id AND r.tipo = 'DEFINITIVO'
                     ORDER BY r.data_recebimento DESC LIMIT 1) AS definitivo
              FROM obras.obra o
              JOIN contratos.contrato c ON c.id = o.contrato_id
            """;

    private final NamedParameterJdbcTemplate jdbc;

    ObrasParaImoveisService(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Obra> obras(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return jdbc.query(SELECT + " WHERE o.id IN (:ids) ORDER BY o.nome", new MapSqlParameterSource("ids", ids),
                (rs, n) -> obra(rs));
    }

    @Override
    public List<Obra> pesquisar(String texto) {
        String t = texto == null ? "" : texto.trim().toLowerCase();
        return jdbc.query(SELECT + """
                 WHERE (:t = '' OR lower(o.nome) LIKE :like OR (c.numero || '/' || c.ano) LIKE :like
                        OR lower(c.objeto) LIKE :like)
                 ORDER BY c.ano DESC, c.numero DESC
                 LIMIT 50
                """, new MapSqlParameterSource("t", t).addValue("like", "%" + t + "%"), (rs, n) -> obra(rs));
    }

    private static Obra obra(ResultSet rs) throws SQLException {
        int s = rs.getInt("situacao");
        Integer situacao = rs.wasNull() ? null : s;
        return new Obra(rs.getLong("id"), rs.getString("nome"), rs.getLong("contrato_id"), situacao,
                rs.getString("situacao_nome"), data(rs, "data_inicio_obra"),
                data(rs, "definitivo"));
    }

    private static LocalDate data(ResultSet rs, String coluna) throws SQLException {
        Date d = rs.getDate(coluna);
        return d == null ? null : d.toLocalDate();
    }
}
