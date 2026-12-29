package br.gov.sp.defensoria.grp.unidades;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import java.text.Collator;
import java.time.LocalDate;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** O que os outros módulos precisam do cadastro de Unidades. */
@Service
@Transactional(readOnly = true)
public class UnidadesDaDefensoria {

    private static final String EM_USO = "EXISTS (SELECT 1 FROM unidades.periodo_unidade p WHERE p.unidade_id = a.id"
            + " AND p.inicio <= current_date AND coalesce(p.fim, current_date) >= current_date)";

    private final JdbcClient jdbc;

    UnidadesDaDefensoria(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Nome de hoje de cada Unidade ou Regional, também das que já não estão em uso. */
    public Map<Long, String> nomes() {
        return jdbc.sql("SELECT id, nome FROM unidades.unidade_atual").query((rs, i) -> Map.entry(rs.getLong(1), rs.getString(2)))
                .stream().collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    /** Código e nome das Unidades que o fornecedor pode escolher na data, em ordem alfabética. */
    public Map<String, String> doPortal(LocalDate data) {
        Collator alfabetica = Collator.getInstance(Locale.of("pt", "BR"));
        Map<String, String> porCodigo = new LinkedHashMap<>();
        jdbc.sql("SELECT u.codigo, p.nome FROM unidades.unidade u JOIN unidades.periodo_unidade p ON p.unidade_id = u.id"
                        + " WHERE u.no_portal AND p.inicio <= :data AND coalesce(p.fim, :data) >= :data")
                .param("data", data).query((rs, i) -> Map.entry(rs.getString(1), rs.getString(2))).list().stream()
                .sorted(Map.Entry.comparingByValue(alfabetica)).forEach(e -> porCodigo.put(e.getKey(), e.getValue()));
        return porCodigo;
    }

    /** A Unidade precisa existir e estar em uso hoje; a que já estava gravada continua aceita. */
    public void exigirUnidade(Long id, Long anterior) {
        exigir(id, anterior, false);
    }

    public void exigirRegional(Long id, Long anterior) {
        exigir(id, anterior, true);
    }

    public void exigirUnidades(Collection<Long> ids, Collection<Long> anteriores) {
        ids.forEach(id -> exigir(id, anteriores.contains(id) ? id : null, false));
    }

    private void exigir(Long id, Long anterior, boolean regional) {
        if (id == null) {
            return;
        }
        record Achada(String nome, boolean emUso) {
        }
        List<Achada> achada = jdbc.sql("SELECT a.nome, " + EM_USO + " FROM unidades.unidade_atual a"
                        + " WHERE a.id = ? AND a.eh_regional = ?").params(id, regional)
                .query((rs, i) -> new Achada(rs.getString(1), rs.getBoolean(2))).list();
        if (achada.isEmpty()) {
            throw new RegraNegocioException(regional ? "Escolha a Regional na lista." : "Escolha a Unidade na lista.");
        }
        if (!achada.getFirst().emUso() && !Objects.equals(id, anterior)) {
            throw new RegraNegocioException("“" + achada.getFirst().nome() + "” não está em uso.");
        }
    }
}
