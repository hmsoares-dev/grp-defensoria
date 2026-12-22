package br.gov.sp.defensoria.grp.licitacoes.aplicacao;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.TipoItem;
import br.gov.sp.defensoria.grp.licitacoes.pncp.ClienteCompras;
import br.gov.sp.defensoria.grp.licitacoes.pncp.ClientePncp.Resposta;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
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
 * Classes de material (CATMAT) e grupos de serviço (CATSER), que o PNCP exige em cada item do PCA. A lista vem dos
 * dados abertos do Compras.gov.br; até ser carregada, a classe é digitada.
 */
@Service
public class CatalogoComprasService {

    public record Classe(TipoItem tipo, String codigo, String nome) {
    }

    private static final int MAX_PAGINAS = 50;

    private final NamedParameterJdbcTemplate jdbc;
    private final ClienteCompras cliente;
    private final TransactionTemplate transacao;
    private final JsonMapper json;

    CatalogoComprasService(NamedParameterJdbcTemplate jdbc, ClienteCompras cliente, PlatformTransactionManager transacoes,
                           JsonMapper json) {
        this.jdbc = jdbc;
        this.cliente = cliente;
        this.transacao = new TransactionTemplate(transacoes);
        this.json = json;
    }

    @Transactional(readOnly = true)
    public List<Classe> classes() {
        return jdbc.query("SELECT tipo, codigo, nome FROM licitacoes.catalogo_compras WHERE ativo ORDER BY tipo, nome",
                (rs, n) -> new Classe(TipoItem.valueOf(rs.getString("tipo")), rs.getString("codigo"), rs.getString("nome")));
    }

    /** Busca as duas listas e só grava com ambas completas; o que saiu do catálogo fica inativo. */
    @Transactional(propagation = Propagation.NEVER)
    public Map<TipoItem, Integer> atualizar() {
        Map<TipoItem, List<Classe>> lidas = new EnumMap<>(TipoItem.class);
        lidas.put(TipoItem.MATERIAL, ler(TipoItem.MATERIAL, "/modulo-material/2_consultarClasseMaterial", "Classe"));
        lidas.put(TipoItem.SERVICO, ler(TipoItem.SERVICO, "/modulo-servico/3_consultarGrupoServico", "Grupo"));
        return transacao.execute(tx -> {
            jdbc.update("UPDATE licitacoes.catalogo_compras SET ativo = FALSE, atualizado_em = now()", Map.of());
            Map<TipoItem, Integer> total = new EnumMap<>(TipoItem.class);
            lidas.forEach((tipo, lista) -> {
                for (Classe c : lista) {
                    jdbc.update("""
                            INSERT INTO licitacoes.catalogo_compras (tipo, codigo, nome) VALUES (:t, :c, :n)
                            ON CONFLICT (tipo, codigo) DO UPDATE SET nome = :n, ativo = TRUE, atualizado_em = now()
                            """, new MapSqlParameterSource("t", tipo.name()).addValue("c", c.codigo()).addValue("n", c.nome()));
                }
                total.put(tipo, lista.size());
            });
            return total;
        });
    }

    private List<Classe> ler(TipoItem tipo, String servico, String campo) {
        List<Classe> lista = new ArrayList<>();
        for (int pagina = 1; pagina <= MAX_PAGINAS; pagina++) {
            Resposta r = cliente.consultar(servico + "?pagina=" + pagina);
            if (!r.sucesso()) {
                throw new RegraNegocioException("O Compras.gov.br não devolveu o catálogo (HTTP " + r.status() + ").");
            }
            JsonNode raiz = json.readTree(r.corpo());
            for (JsonNode n : raiz.path("resultado")) {
                String nome = n.path("nome" + campo).asString("").replaceAll("\\s+", " ").trim();
                if (n.hasNonNull("codigo" + campo) && !nome.isEmpty() && n.path("status" + campo).asBoolean(true)) {
                    lista.add(new Classe(tipo, n.get("codigo" + campo).asString(),
                            nome.length() > 255 ? nome.substring(0, 255) : nome));
                }
            }
            if (raiz.path("paginasRestantes").asInt(0) <= 0) {
                if (lista.isEmpty()) {
                    break;
                }
                return lista;
            }
        }
        throw new RegraNegocioException("O Compras.gov.br devolveu o catálogo incompleto. Nada foi alterado; tente de novo mais tarde.");
    }

    /** Código da classe ou do grupo com este nome (sem diferenciar maiúsculas e acentos), se houver um só. */
    static String codigoPeloNome(List<Classe> classes, TipoItem tipo, String nome) {
        if (nome == null) {
            return null;
        }
        String procurado = PlanilhasPca.normalizar(nome);
        List<Classe> achadas = classes.stream()
                .filter(c -> c.tipo() == tipo && PlanilhasPca.normalizar(c.nome()).equals(procurado)).toList();
        return achadas.size() == 1 ? achadas.getFirst().codigo() : null;
    }
}
