package br.gov.sp.defensoria.grp.licitacoes.aplicacao;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Tabelas de domínio do PNCP (modalidades, amparos legais, categorias, tipos de documento...). */
@Service
@Transactional
public class DominioPncpService {

    /** Cada tabela e o serviço de consulta do PNCP que a devolve. */
    public enum Tabela {
        MODALIDADE("Modalidades", "/v1/modalidades"),
        INSTRUMENTO_CONVOCATORIO("Instrumentos convocatórios", "/v1/tipos-instrumentos-convocatorios"),
        MODO_DISPUTA("Modos de disputa", "/v1/modos-disputas"),
        CRITERIO_JULGAMENTO("Critérios de julgamento", "/v1/criterios-julgamentos"),
        AMPARO_LEGAL("Amparos legais", "/v1/amparos-legais"),
        CATEGORIA_ITEM_PCA("Categorias de item do PCA", "/v1/categoriaItemPcas"),
        CATALOGO("Catálogos", "/v1/catalogos"),
        TIPO_DOCUMENTO("Tipos de documento", "/v1/tipos-documentos"),
        TIPO_BENEFICIO("Benefícios ME/EPP", null);

        private final String nome;
        private final String servico;

        Tabela(String nome, String servico) {
            this.nome = nome;
            this.servico = servico;
        }

        public String nome() {
            return nome;
        }

        public String servico() {
            return servico;
        }
    }

    public record Codigo(int codigo, String nome, boolean ativo) {
    }

    private final NamedParameterJdbcTemplate jdbc;
    private final Map<Tabela, Map<Integer, Codigo>> cache = new ConcurrentHashMap<>();

    DominioPncpService(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public Map<Integer, Codigo> tabela(Tabela t) {
        return cache.computeIfAbsent(t, k -> {
            Map<Integer, Codigo> m = new LinkedHashMap<>();
            jdbc.query("SELECT codigo, nome, ativo FROM licitacoes.dominio_pncp WHERE tabela = :t ORDER BY codigo",
                    new MapSqlParameterSource("t", k.name()),
                    rs -> {
                        m.put(rs.getInt("codigo"), new Codigo(rs.getInt("codigo"), rs.getString("nome"), rs.getBoolean("ativo")));
                    });
            return m;
        });
    }

    @Transactional(readOnly = true)
    public Map<Tabela, List<Codigo>> todas() {
        Map<Tabela, List<Codigo>> m = new LinkedHashMap<>();
        Arrays.stream(Tabela.values()).forEach(t -> m.put(t, List.copyOf(tabela(t).values())));
        return m;
    }

    public String nome(Tabela t, Integer codigo) {
        if (codigo == null) {
            return null;
        }
        Codigo c = tabela(t).get(codigo);
        return c == null ? "Código " + codigo : c.nome();
    }

    /** Confere se o código existe e está ativo (o já gravado pode continuar, mesmo inativado depois). */
    public void exigir(Tabela t, Integer codigo, Integer atual) {
        if (codigo == null) {
            return;
        }
        Codigo c = tabela(t).get(codigo);
        if (c == null || !c.ativo() && !codigo.equals(atual)) {
            throw new RegraNegocioException(t.nome() + ": código " + codigo + " não existe no PNCP ou está inativo.");
        }
    }

    /** Grava a lista que veio do PNCP: inclui os novos, atualiza nomes e inativa os que sumiram. */
    public int atualizar(Tabela t, List<Codigo> recebidos) {
        if (recebidos.isEmpty()) {
            return 0;
        }
        jdbc.update("UPDATE licitacoes.dominio_pncp SET ativo = FALSE, atualizado_em = now() WHERE tabela = :t",
                new MapSqlParameterSource("t", t.name()));
        for (Codigo c : recebidos) {
            jdbc.update("""
                    INSERT INTO licitacoes.dominio_pncp (tabela, codigo, nome, ativo) VALUES (:t, :c, :n, :a)
                    ON CONFLICT (tabela, codigo) DO UPDATE SET nome = :n, ativo = :a, atualizado_em = now()
                    """, new MapSqlParameterSource("t", t.name()).addValue("c", c.codigo())
                    .addValue("n", c.nome().length() > 500 ? c.nome().substring(0, 500) : c.nome()).addValue("a", c.ativo()));
        }
        cache.remove(t);
        return recebidos.size();
    }
}
