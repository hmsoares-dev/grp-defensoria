package br.gov.sp.defensoria.grp.comum.auditoria;

import br.gov.sp.defensoria.grp.comum.Liberacao;
import br.gov.sp.defensoria.grp.comum.acesso.Area;
import br.gov.sp.defensoria.grp.comum.acesso.ServicoAcesso;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Grava eventos na trilha de auditoria (comum.evento_auditoria), na mesma transação da operação
 * auditada: se a operação for desfeita, o evento também é; se o evento não puder ser gravado, a
 * operação não é concluída. A trilha é só de inclusão.
 */
@Component
public class RegistroAuditoria {

    private static final String INSERIR = """
            INSERT INTO comum.evento_auditoria
                (ocorrido_em, usuario, modulo, tipo, objeto, tabela, registro_id, descricao, motivo, alteracoes)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""";

    private final JdbcTemplate jdbc;
    private final JsonMapper json;
    private final boolean local;

    RegistroAuditoria(JdbcTemplate jdbc, JsonMapper json, Environment ambiente) {
        this.jdbc = jdbc;
        this.json = json;
        this.local = ambiente.acceptsProfiles(Profiles.of("local"));
    }

    /**
     * Usuário da requisição (login do AD). Sem login: "local" no computador de desenvolvimento
     * (onde se usa o GRP sem login) e "sistema" nas cargas automáticas.
     */
    public String usuarioAtual() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        if (a == null || !a.isAuthenticated() || a instanceof AnonymousAuthenticationToken) {
            return local ? ServicoAcesso.LOGIN_LOCAL : "sistema";
        }
        return a.getName();
    }

    /** Registra um evento montado pela própria operação (ex.: mudança de perfil de um usuário). */
    public void registrar(Area modulo, TipoEvento tipo, String objeto, String tabela, Object registroId, String descricao,
            String motivo, List<EventoAuditoria.Alteracao> alteracoes) {
        EventoAuditoria evento = new EventoAuditoria(Instant.now(), usuarioAtual(), modulo, tipo, objeto, tabela,
                Optional.ofNullable(registroId).map(String::valueOf).orElse(null), descricao, motivo, alteracoes);
        jdbc.execute((ConnectionCallback<Void>) c -> {
            gravar(c, evento);
            return null;
        });
    }

    /** Grava na conexão dada (usada também durante o flush do Hibernate, na conexão da sessão). */
    void gravar(Connection conexao, EventoAuditoria e) throws SQLException {
        try (PreparedStatement ps = conexao.prepareStatement(INSERIR)) {
            ps.setObject(1, OffsetDateTime.ofInstant(e.ocorridoEm(), ZoneOffset.UTC));
            ps.setString(2, limitar(e.usuario(), 100));
            ps.setString(3, e.modulo().chave());
            ps.setString(4, e.tipo().name());
            ps.setString(5, limitar(e.objeto(), 80));
            ps.setString(6, limitar(e.tabela(), 80));
            ps.setString(7, limitar(e.registroId(), 40));
            ps.setString(8, limitar(e.descricao(), 500));
            ps.setString(9, limitar(e.motivo() != null ? e.motivo() : Liberacao.justificativaUsada(), 2000));
            if (e.alteracoes() == null || e.alteracoes().isEmpty()) {
                ps.setNull(10, Types.VARCHAR);
            } else {
                ps.setString(10, json.writeValueAsString(e.alteracoes()));
            }
            ps.executeUpdate();
        }
    }

    static String limitar(String texto, int maximo) {
        if (texto == null || texto.length() <= maximo) {
            return texto;
        }
        return texto.substring(0, maximo - 1) + "…";
    }
}
