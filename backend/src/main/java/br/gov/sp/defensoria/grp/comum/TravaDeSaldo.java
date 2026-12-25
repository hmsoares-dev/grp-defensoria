package br.gov.sp.defensoria.grp.comum;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Põe em fila quem vai gastar o mesmo saldo. Sem isto, dois empenhos gravados ao mesmo tempo leem o mesmo saldo e
 * os dois passam. A segunda gravação espera a primeira terminar e só então lê o saldo.
 * <p>
 * Regras de uso: chamar <b>antes</b> de carregar o registro e de somar o que já foi gasto (o que já foi carregado
 * na transação não é relido), e sempre na ordem documento (contrato, despesa, alteração, ata) e depois dotações.
 */
@Component
@Transactional(propagation = Propagation.MANDATORY)
public class TravaDeSaldo {

    private final JdbcTemplate jdbc;

    TravaDeSaldo(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Segura os registros até o fim da transação. Consultas continuam livres, e registros ligados a eles também
     * (FOR NO KEY UPDATE não briga com as chaves estrangeiras). Ids que não existem são ignorados.
     *
     * @param tabela nome completo da tabela, sempre uma constante do código ("orcamento.dotacao_inicial")
     */
    public void travar(String tabela, Collection<Long> ids) {
        if (!tabela.matches("[a-z_]+\\.[a-z_]+")) {
            throw new IllegalArgumentException("Tabela inválida: " + tabela);
        }
        // Um por um e em ordem crescente: duas gravações com as mesmas dotações nunca esperam uma pela outra
        List<Long> ordenados = ids.stream().filter(Objects::nonNull).distinct().sorted().toList();
        for (Long id : ordenados) {
            jdbc.query("SELECT id FROM " + tabela + " WHERE id = ? FOR NO KEY UPDATE", rs -> null, id);
        }
    }

    public void travar(String tabela, Long id) {
        travar(tabela, id == null ? List.of() : List.of(id));
    }
}
