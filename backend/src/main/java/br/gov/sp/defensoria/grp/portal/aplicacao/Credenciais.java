package br.gov.sp.defensoria.grp.portal.aplicacao;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegrasDoSistema;
import br.gov.sp.defensoria.grp.contratos.FornecedoresParaPortal;
import br.gov.sp.defensoria.grp.contratos.FornecedoresParaPortal.Fornecedor;
import br.gov.sp.defensoria.grp.portal.dominio.AcessoFornecedor;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Senha, convite e sessão do portal. O banco só guarda resumos (hash): o convite e o código da sessão não podem ser
 * lidos de lá. Não usa JPA de propósito, para que nada disto entre na trilha de auditoria.
 */
@Service
public class Credenciais {

    private static final String CONVITE_INVALIDO =
            "Este convite não vale mais: já foi usado, venceu ou foi trocado por outro. Peça um novo à Defensoria.";
    private static final String LOGIN_INVALIDO = "E-mail ou senha incorretos.";
    /** Mesmo em uso contínuo, a sessão termina. */
    private static final Duration SESSAO_MAXIMA = Duration.ofHours(12);
    /** O bcrypt só considera os primeiros 72 bytes. */
    private static final int SENHA_MAXIMA_BYTES = 72;

    private final JdbcTemplate jdbc;
    private final AcessoFornecedorRepository acessos;
    private final FornecedoresParaPortal fornecedores;
    private final RegrasDoSistema regras;
    private final BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder();
    private final SecureRandom sorteio = new SecureRandom();
    /** Conferido quando o e-mail não existe, para a resposta demorar o mesmo e não revelar quem tem cadastro. */
    private final String hashQualquer;

    Credenciais(JdbcTemplate jdbc, AcessoFornecedorRepository acessos, FornecedoresParaPortal fornecedores,
            RegrasDoSistema regras) {
        this.jdbc = jdbc;
        this.acessos = acessos;
        this.fornecedores = fornecedores;
        this.regras = regras;
        this.hashQualquer = bcrypt.encode(novoCodigo());
    }

    public record Convite(String nome, String email, String fornecedor, int senhaMinima) {
    }

    /** Gera um convite novo. O anterior e a senha deixam de valer, e quem estava dentro sai. */
    @Transactional
    String convidar(Long acessoId) {
        String codigo = novoCodigo();
        Instant expira = Instant.now().plus(Duration.ofDays(regra(RegraSistema.PORTAL_VALIDADE_CONVITE)));
        jdbc.update("""
                INSERT INTO portal.credencial (acesso_id, convite_hash, convite_expira_em) VALUES (?, ?, ?)
                ON CONFLICT (acesso_id) DO UPDATE SET senha_hash = NULL, convite_hash = EXCLUDED.convite_hash,
                    convite_expira_em = EXCLUDED.convite_expira_em, tentativas = 0, bloqueado_ate = NULL
                """, acessoId, resumo(codigo), noBanco(expira));
        encerrarSessoes(acessoId);
        return codigo;
    }

    @Transactional(readOnly = true)
    public Convite convite(String codigo) {
        FornecedorLogado f = doConvite(codigo);
        return new Convite(f.pessoa(), f.email(), f.fornecedor(), regra(RegraSistema.PORTAL_SENHA_MINIMA));
    }

    /** Cria a senha com o convite, que só serve uma vez, e já abre a sessão. */
    @Transactional
    public String ativar(String codigo, String senha) {
        FornecedorLogado f = doConvite(codigo);
        exigirSenhaForte(senha, f.email());
        // a condição no convite impede que dois usos ao mesmo tempo passem
        if (jdbc.update("""
                UPDATE portal.credencial SET senha_hash = ?, convite_hash = NULL, convite_expira_em = NULL, tentativas = 0,
                       bloqueado_ate = NULL WHERE acesso_id = ? AND convite_hash = ?
                """, bcrypt.encode(senha), f.acessoId(), resumo(codigo)) == 0) {
            throw new RegraNegocioException(CONVITE_INVALIDO);
        }
        return abrirSessao(f.acessoId());
    }

    /** Sem transação: a contagem de senhas erradas precisa ficar gravada mesmo com a recusa. */
    public String entrar(String email, String senha) {
        Optional<AcessoFornecedor> acesso = acessos.findByEmail(AcessoFornecedor.normalizar(email));
        List<Map<String, Object>> linhas = acesso.isEmpty() ? List.of() : jdbc.queryForList(
                "SELECT senha_hash, bloqueado_ate > now() AS bloqueado FROM portal.credencial WHERE acesso_id = ?", acesso.get().getId());
        String hash = linhas.isEmpty() ? null : (String) linhas.getFirst().get("senha_hash");
        if (hash != null && Boolean.TRUE.equals(linhas.getFirst().get("bloqueado"))) {
            throw new RegraNegocioException("Entrada bloqueada por excesso de senhas erradas. Espere alguns minutos e tente de novo.");
        }
        boolean confere = bcrypt.matches(cabe(senha) ? senha : "", hash == null ? hashQualquer : hash) && hash != null;
        if (!confere) {
            if (hash != null) {
                registrarErro(acesso.get().getId());
            }
            throw new RegraNegocioException(LOGIN_INVALIDO);
        }
        Long id = acesso.get().getId();
        if (logado(acesso.get()).isEmpty()) {
            throw new RegraNegocioException("Seu acesso ao portal está suspenso. Fale com a Defensoria.");
        }
        jdbc.update("UPDATE portal.credencial SET tentativas = 0, bloqueado_ate = NULL WHERE acesso_id = ?", id);
        return abrirSessao(id);
    }

    private void registrarErro(Long acessoId) {
        jdbc.update("""
                UPDATE portal.credencial
                   SET bloqueado_ate = CASE WHEN tentativas + 1 >= ? THEN now() + make_interval(mins => ?) ELSE bloqueado_ate END,
                       tentativas = CASE WHEN tentativas + 1 >= ? THEN 0 ELSE tentativas + 1 END
                 WHERE acesso_id = ?
                """, regra(RegraSistema.PORTAL_TENTATIVAS_LOGIN), regra(RegraSistema.PORTAL_BLOQUEIO_LOGIN),
                regra(RegraSistema.PORTAL_TENTATIVAS_LOGIN), acessoId);
    }

    /** Troca a senha e encerra as outras sessões da pessoa. Devolve o código da sessão nova. */
    @Transactional
    public String trocarSenha(FornecedorLogado f, String atual, String nova) {
        String hash = jdbc.queryForObject("SELECT senha_hash FROM portal.credencial WHERE acesso_id = ?", String.class, f.acessoId());
        if (hash == null || !cabe(atual) || !bcrypt.matches(atual, hash)) {
            throw new RegraNegocioException("A senha atual não confere.");
        }
        exigirSenhaForte(nova, f.email());
        jdbc.update("UPDATE portal.credencial SET senha_hash = ? WHERE acesso_id = ?", bcrypt.encode(nova), f.acessoId());
        encerrarSessoes(f.acessoId());
        return abrirSessao(f.acessoId());
    }

    /** De quem é a sessão, se ela ainda vale. Cada uso adia o fim por falta de uso. */
    @Transactional
    public Optional<FornecedorLogado> daSessao(String codigo) {
        if (codigo == null || codigo.isBlank()) {
            return Optional.empty();
        }
        String resumo = resumo(codigo);
        List<Long> ids = jdbc.queryForList("SELECT acesso_id FROM portal.sessao WHERE token_hash = ? AND expira_em > now()",
                Long.class, resumo);
        Optional<FornecedorLogado> logado = ids.stream().findFirst().flatMap(acessos::findById).flatMap(this::logado);
        logado.ifPresent(f -> jdbc.update("""
                UPDATE portal.sessao SET expira_em = LEAST(now() + make_interval(mins => ?), criada_em + make_interval(hours => ?))
                 WHERE token_hash = ?
                """, regra(RegraSistema.PORTAL_TEMPO_SEM_USO), (int) SESSAO_MAXIMA.toHours(), resumo));
        return logado;
    }

    public void sair(String codigo) {
        if (codigo != null) {
            jdbc.update("DELETE FROM portal.sessao WHERE token_hash = ?", resumo(codigo));
        }
    }

    void encerrarSessoes(Long acessoId) {
        jdbc.update("DELETE FROM portal.sessao WHERE acesso_id = ?", acessoId);
    }

    /** Situação da senha de cada acesso, para a tela da Defensoria. */
    record Estado(boolean comSenha, Instant conviteExpiraEm, Instant ultimoAcessoEm) {
    }

    Map<Long, Estado> estados() {
        Map<Long, Estado> estados = new java.util.HashMap<>();
        jdbc.query("SELECT acesso_id, senha_hash IS NOT NULL AS com_senha, convite_expira_em, ultimo_acesso_em FROM portal.credencial",
                rs -> {
                    estados.put(rs.getLong("acesso_id"), new Estado(rs.getBoolean("com_senha"),
                            instante(rs.getObject("convite_expira_em", OffsetDateTime.class)),
                            instante(rs.getObject("ultimo_acesso_em", OffsetDateTime.class))));
                });
        return estados;
    }

    private String abrirSessao(Long acessoId) {
        String codigo = novoCodigo();
        jdbc.update("DELETE FROM portal.sessao WHERE expira_em <= now()");
        jdbc.update("INSERT INTO portal.sessao (token_hash, acesso_id, expira_em) VALUES (?, ?, now() + make_interval(mins => ?))",
                resumo(codigo), acessoId, regra(RegraSistema.PORTAL_TEMPO_SEM_USO));
        jdbc.update("UPDATE portal.credencial SET ultimo_acesso_em = now() WHERE acesso_id = ?", acessoId);
        return codigo;
    }

    private FornecedorLogado doConvite(String codigo) {
        return jdbc.queryForList("SELECT acesso_id FROM portal.credencial WHERE convite_hash = ? AND convite_expira_em > now()",
                        Long.class, resumo(codigo))
                .stream().findFirst().flatMap(acessos::findById).flatMap(this::logado)
                .orElseThrow(() -> new RegraNegocioException(CONVITE_INVALIDO));
    }

    /** Vazio se o acesso foi retirado ou se o fornecedor está inativo no cadastro. */
    private Optional<FornecedorLogado> logado(AcessoFornecedor a) {
        Fornecedor f = fornecedores.fornecedores(List.of(a.getFornecedorId())).get(a.getFornecedorId());
        return !a.isAtivo() || f == null || !f.ativo() ? Optional.empty()
                : Optional.of(new FornecedorLogado(a.getId(), f.id(), a.getNome(), a.getEmail(), f.documento(), f.nome()));
    }

    private void exigirSenhaForte(String senha, String email) {
        int minimo = regra(RegraSistema.PORTAL_SENHA_MINIMA);
        if (senha.length() < minimo) {
            throw new RegraNegocioException("A senha precisa ter ao menos " + minimo + " caracteres.");
        }
        if (!cabe(senha)) {
            throw new RegraNegocioException("A senha é longa demais. Use até 60 caracteres.");
        }
        if (senha.equalsIgnoreCase(email) || senha.chars().distinct().count() < 5) {
            throw new RegraNegocioException("Esta senha é fácil de adivinhar. Escolha outra, com letras e números variados.");
        }
    }

    private static boolean cabe(String senha) {
        return senha.getBytes(StandardCharsets.UTF_8).length <= SENHA_MAXIMA_BYTES;
    }

    private int regra(RegraSistema r) {
        return regras.inteiro(r, LocalDate.now());
    }

    private String novoCodigo() {
        byte[] b = new byte[32];
        sorteio.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    /** O código é aleatório e longo: um resumo simples basta (a senha usa bcrypt). */
    private static String resumo(String codigo) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(codigo.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static OffsetDateTime noBanco(Instant i) {
        return i.atOffset(ZoneOffset.UTC);
    }

    private static Instant instante(OffsetDateTime d) {
        return d == null ? null : d.toInstant();
    }
}
