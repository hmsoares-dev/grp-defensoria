package br.gov.sp.defensoria.grp.comum.copia;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Tabela comum.copia_seguranca. Por JDBC, para as cópias de todo dia não encherem a trilha de auditoria. */
@Repository
class RegistroCopias {

    private final JdbcTemplate jdbc;

    RegistroCopias(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    void gravar(CopiaSeguranca c) {
        jdbc.update("""
                INSERT INTO comum.copia_seguranca (iniciada_em, terminada_em, automatica, solicitada_por, arquivo, tamanho,
                    sha256, erro, segundo_arquivo, erro_segunda) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""",
                Timestamp.from(c.iniciadaEm()), Timestamp.from(c.terminadaEm()), c.automatica(), c.solicitadaPor(),
                c.arquivo(), c.tamanho(), c.sha256(), c.erro(), c.segundoArquivo(), c.erroSegunda());
    }

    List<CopiaSeguranca> ultimas(int limite) {
        return jdbc.query("SELECT * FROM comum.copia_seguranca ORDER BY iniciada_em DESC, id DESC LIMIT ?", RegistroCopias::ler, limite);
    }

    Optional<CopiaSeguranca> ultimaBoa() {
        return jdbc.query("SELECT * FROM comum.copia_seguranca WHERE erro IS NULL ORDER BY iniciada_em DESC, id DESC LIMIT 1",
                RegistroCopias::ler).stream().findFirst();
    }

    /** As boas que ainda têm arquivo, da mais nova para a mais antiga. */
    List<CopiaSeguranca> guardadas() {
        return jdbc.query("""
                SELECT * FROM comum.copia_seguranca WHERE erro IS NULL AND apagada_em IS NULL
                ORDER BY iniciada_em DESC, id DESC""", RegistroCopias::ler);
    }

    void marcarApagada(Long id) {
        jdbc.update("UPDATE comum.copia_seguranca SET apagada_em = now() WHERE id = ?", id);
    }

    private static CopiaSeguranca ler(ResultSet r, int linha) throws SQLException {
        return new CopiaSeguranca(r.getLong("id"), instante(r, "iniciada_em"), instante(r, "terminada_em"),
                r.getBoolean("automatica"), r.getString("solicitada_por"), r.getString("arquivo"),
                r.getObject("tamanho", Long.class), r.getString("sha256"), r.getString("erro"),
                r.getString("segundo_arquivo"), r.getString("erro_segunda"), instante(r, "apagada_em"));
    }

    private static Instant instante(ResultSet r, String coluna) throws SQLException {
        Timestamp t = r.getTimestamp(coluna);
        return t == null ? null : t.toInstant();
    }
}
