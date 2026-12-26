package br.gov.sp.defensoria.grp.licitacoes.aplicacao;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.licitacoes.pncp.ClienteCompras;
import br.gov.sp.defensoria.grp.licitacoes.pncp.ClientePncp.Resposta;
import java.text.Normalizer;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * PDMs (Padrão Descritivo de Material) do CATMAT, a mesma base da consulta pública do Comprasnet, copiada dos dados
 * abertos do Compras.gov.br. A pesquisa é feita na cópia, sem depender do site.
 */
@Service
public class CatalogoPdmService {

    public record Pdm(String codigo, String nome, String classeCodigo, String classeNome) {
    }

    /** Quantos PDMs ativos há na cópia e quando ela foi atualizada. */
    public record Situacao(int total, Instant atualizadoEm) {
    }

    private static final int POR_PAGINA = 500;
    private static final int MAX_PAGINAS = 200;
    private static final int MAX_RESULTADOS = 50;
    private static final int TENTATIVAS = 3;
    private static final RowMapper<Pdm> PDM = (rs, n) -> new Pdm(rs.getString("codigo"), rs.getString("nome"),
            rs.getString("classe_codigo"), rs.getString("classe_nome"));

    private final NamedParameterJdbcTemplate jdbc;
    private final ClienteCompras cliente;
    private final TransactionTemplate transacao;
    private final JsonMapper json;

    CatalogoPdmService(NamedParameterJdbcTemplate jdbc, ClienteCompras cliente, PlatformTransactionManager transacoes,
                       JsonMapper json) {
        this.jdbc = jdbc;
        this.cliente = cliente;
        this.transacao = new TransactionTemplate(transacoes);
        this.json = json;
    }

    @Transactional(readOnly = true)
    public Situacao situacao() {
        return jdbc.queryForObject("SELECT count(*) AS total, max(atualizado_em) AS em FROM licitacoes.catalogo_pdm WHERE ativo",
                Map.of(), (rs, n) -> new Situacao(rs.getInt("total"),
                        rs.getTimestamp("em") == null ? null : rs.getTimestamp("em").toInstant()));
    }

    /**
     * Procura pelo código (ou começo dele) ou por palavras do nome, em qualquer ordem e sem diferenciar acentos. Os da
     * classe informada vêm primeiro; sem texto, lista só os dela.
     */
    @Transactional(readOnly = true)
    public List<Pdm> pesquisar(String texto, String classe) {
        String t = simplificar(texto);
        String daClasse = classe == null || classe.isBlank() ? "" : classe.trim();
        MapSqlParameterSource p = new MapSqlParameterSource("classe", daClasse).addValue("inicio", literal(t) + "%")
                .addValue("max", MAX_RESULTADOS);
        StringBuilder filtro = new StringBuilder();
        if (t.isEmpty()) {
            if (daClasse.isEmpty()) {
                return List.of();
            }
            filtro.append(" AND classe_codigo = :classe");
        } else {
            int n = 0;
            for (String palavra : t.split(" ")) {
                filtro.append(" AND (busca LIKE :p").append(n).append(" OR codigo::text LIKE :c").append(n).append(")");
                p.addValue("p" + n, "%" + literal(palavra) + "%").addValue("c" + n, literal(palavra) + "%");
                n++;
            }
        }
        return jdbc.query("SELECT codigo, nome, classe_codigo, classe_nome FROM licitacoes.catalogo_pdm WHERE ativo" + filtro
                + " ORDER BY (classe_codigo = :classe) DESC, (busca LIKE :inicio OR codigo::text LIKE :inicio) DESC, nome, codigo"
                + " LIMIT :max", p, PDM);
    }

    /** O PDM com este código ou, sem código, o único com este nome (na classe, se ela veio); senão, nulo. */
    @Transactional(readOnly = true)
    public Pdm achar(String codigo, String nome, String classe) {
        String c = codigo == null || codigo.isBlank() ? nome : codigo;
        if (c == null || c.isBlank()) {
            return null;
        }
        if (c.trim().matches("\\d{1,18}")) {
            return unico(jdbc.query("SELECT * FROM licitacoes.catalogo_pdm WHERE ativo AND codigo = :c",
                    Map.of("c", Long.parseLong(c.trim())), PDM));
        }
        if (codigo != null && !codigo.isBlank()) {
            return null;
        }
        return unico(jdbc.query("""
                SELECT * FROM licitacoes.catalogo_pdm
                 WHERE ativo AND busca = :b AND (:classe = '' OR classe_codigo = :classe)
                """, Map.of("b", simplificar(nome), "classe", classe == null ? "" : classe.trim()), PDM));
    }

    /** Copia a base inteira e só grava com todas as páginas lidas; o que saiu do catálogo fica inativo. */
    @Transactional(propagation = Propagation.NEVER)
    public Situacao atualizar() {
        Map<Long, Pdm> lidos = ler();
        transacao.executeWithoutResult(tx -> {
            jdbc.update("UPDATE licitacoes.catalogo_pdm SET ativo = FALSE WHERE ativo", Map.of());
            jdbc.batchUpdate("""
                    INSERT INTO licitacoes.catalogo_pdm (codigo, nome, classe_codigo, classe_nome, busca)
                    VALUES (:codigo, :nome, :cc, :cn, :busca)
                    ON CONFLICT (codigo) DO UPDATE SET nome = :nome, classe_codigo = :cc, classe_nome = :cn, busca = :busca,
                                                       ativo = TRUE, atualizado_em = now()
                    """, lidos.entrySet().stream().map(e -> new MapSqlParameterSource("codigo", e.getKey())
                    .addValue("nome", e.getValue().nome()).addValue("cc", e.getValue().classeCodigo())
                    .addValue("cn", e.getValue().classeNome()).addValue("busca", simplificar(e.getValue().nome())))
                    .toArray(MapSqlParameterSource[]::new));
        });
        return situacao();
    }

    private Map<Long, Pdm> ler() {
        Map<Long, Pdm> lidos = new LinkedHashMap<>();
        int registros = 0;
        for (int pagina = 1; pagina <= MAX_PAGINAS; pagina++) {
            JsonNode raiz = json.readTree(pagina(pagina));
            JsonNode resultado = raiz.path("resultado");
            registros += resultado.size();
            for (JsonNode n : resultado) {
                String nome = limpar(n.path("nomePdm").asString(""));
                String classe = limpar(n.path("nomeClasse").asString(""));
                if (n.path("statusPdm").asBoolean(false) && n.hasNonNull("codigoPdm") && n.hasNonNull("codigoClasse")
                        && !nome.isEmpty() && !classe.isEmpty()) {
                    lidos.put(n.get("codigoPdm").asLong(), new Pdm(n.get("codigoPdm").asString(), nome,
                            n.get("codigoClasse").asString(), classe));
                }
            }
            if (raiz.path("paginasRestantes").asInt(0) <= 0) {
                if (lidos.isEmpty() || registros < raiz.path("totalRegistros").asInt(0)) {
                    break;
                }
                return lidos;
            }
        }
        throw new RegraNegocioException("O Compras.gov.br devolveu a lista de PDMs incompleta. Nada foi alterado; tente de novo mais tarde.");
    }

    /** São dezenas de páginas: uma falha passageira do site não pode perder a leitura toda. */
    private String pagina(int pagina) {
        for (int tentativa = 1; ; tentativa++) {
            try {
                Resposta r = cliente.consultar("/modulo-material/3_consultarPdmMaterial?tamanhoPagina=" + POR_PAGINA
                        + "&pagina=" + pagina);
                if (r.sucesso()) {
                    return r.corpo();
                }
                if (tentativa == TENTATIVAS || r.status() < 500 && r.status() != 429) {
                    throw new RegraNegocioException("O Compras.gov.br não devolveu a lista de PDMs (HTTP " + r.status() + ").");
                }
            } catch (RegraNegocioException e) {
                if (tentativa == TENTATIVAS || e.getMessage().contains("HTTP") || Thread.currentThread().isInterrupted()) {
                    throw e;
                }
            }
            try {
                Thread.sleep(1000L * tentativa);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RegraNegocioException("A consulta ao Compras.gov.br foi interrompida.");
            }
        }
    }

    private static Pdm unico(List<Pdm> achados) {
        return achados.size() == 1 ? achados.getFirst() : null;
    }

    /** Alguns nomes vêm entre aspas ou com espaços repetidos. */
    private static String limpar(String s) {
        String t = s.replaceAll("\\s+", " ").trim();
        if (t.length() > 1 && t.startsWith("\"") && t.endsWith("\"")) {
            t = t.substring(1, t.length() - 1).trim();
        }
        return t.length() > 255 ? t.substring(0, 255) : t;
    }

    private static String simplificar(String s) {
        return Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .replaceAll("\\s+", " ").trim().toLowerCase(Locale.ROOT);
    }

    private static String literal(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
