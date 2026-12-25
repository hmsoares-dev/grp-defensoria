package br.gov.sp.defensoria.grp.comum.acesso;

import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Descobre o acesso do usuário da requisição. O login vem do AD (token); os perfis vêm de:
 * <ol>
 *   <li>os perfis dados a ele no módulo Perfis de acesso (tabela comum.usuario);</li>
 *   <li>os grupos/papéis do login cujo nome é o "código" de um perfil (ex.: ADMINISTRADOR);</li>
 *   <li>a lista grp.acesso.administradores (primeiros administradores, para ninguém ficar trancado do lado de fora).</li>
 * </ol>
 * O Administrador Geral é o mais restrito: não vem de grupo do login, só do cadastro do usuário (item 1) ou da
 * lista grp.acesso.administradores-gerais.
 * <p>
 * Usuário marcado como inativo não acessa nada.
 */
@Service
public class ServicoAcesso {

    /** Login usado no ambiente local, sem login de verdade. */
    public static final String LOGIN_LOCAL = "local";

    /** Cabeçalho que, só no ambiente local, faz o GRP se comportar como se o usuário tivesse outro perfil. */
    public static final String CABECALHO_SIMULACAO = "X-GRP-Simular-Perfil";

    private static final String ATRIBUTO = AcessoUsuario.class.getName();

    private final PerfilRepository perfis;
    private final UsuarioRepository usuarios;
    private final Set<String> administradores;
    private final Set<String> administradoresGerais;
    private final boolean local;

    ServicoAcesso(PerfilRepository perfis, UsuarioRepository usuarios, Environment ambiente,
            @Value("${grp.acesso.administradores:}") List<String> administradores,
            @Value("${grp.acesso.administradores-gerais:}") List<String> administradoresGerais) {
        this.perfis = perfis;
        this.usuarios = usuarios;
        this.local = ambiente.acceptsProfiles(Profiles.of("local"));
        this.administradores = logins(administradores);
        this.administradoresGerais = logins(administradoresGerais);
    }

    private static Set<String> logins(List<String> lista) {
        Set<String> logins = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        lista.stream().filter(s -> !s.isBlank()).map(String::strip).forEach(logins::add);
        return logins;
    }

    /** Se dá para simular perfis (só no ambiente local, sem login). */
    public boolean simulacaoDisponivel() {
        return local;
    }

    /** Acesso do usuário da requisição (calculado uma vez por requisição). */
    @Transactional(readOnly = true)
    public AcessoUsuario acessoDe(Authentication autenticacao, HttpServletRequest requisicao) {
        Object guardado = requisicao.getAttribute(ATRIBUTO);
        if (guardado instanceof AcessoUsuario a) {
            return a;
        }
        AcessoUsuario acesso = calcular(autenticacao, requisicao.getHeader(CABECALHO_SIMULACAO));
        requisicao.setAttribute(ATRIBUTO, acesso);
        return acesso;
    }

    private AcessoUsuario calcular(Authentication autenticacao, String simulacao) {
        if (local && semLogin(autenticacao)) {
            // Ambiente local (computador de desenvolvimento): sem login, vale o Administrador,
            // a não ser que esteja simulando um perfil para conferir o que ele vê.
            Optional<Perfil> simulado = Optional.ofNullable(simulacao)
                    .filter(s -> s.matches("\\d{1,18}"))
                    .flatMap(s -> perfis.findById(Long.valueOf(s)));
            if (simulado.isPresent()) {
                return montar(LOGIN_LOCAL, List.of(simulado.get()), simulado.get().getNome());
            }
            return montar(LOGIN_LOCAL, perfis.findByCodigo("ADMINISTRADOR").stream().toList(), null);
        }
        if (semLogin(autenticacao)) {
            return new AcessoUsuario(null, List.of(), Map.of(), false, null);
        }
        String login = autenticacao.getName();
        Optional<Usuario> cadastro = usuarios.buscarPorLogin(login);
        if (cadastro.isPresent() && !cadastro.get().isAtivo()) {
            return new AcessoUsuario(login, List.of(), Map.of(), false, null);
        }
        Set<String> codigos = new TreeSet<>(papeis(autenticacao));
        if (administradores.contains(login)) {
            codigos.add("ADMINISTRADOR");
        }
        Collection<Perfil> dele = new LinkedHashSet<>();
        cadastro.ifPresent(u -> dele.addAll(u.getPerfis()));
        if (!codigos.isEmpty()) {
            dele.addAll(perfis.findByCodigoIn(codigos));
        }
        if (administradoresGerais.contains(login)) {
            perfis.findByAdministradorGeralTrue().ifPresent(dele::add);
        }
        return montar(login, dele, null);
    }

    private static AcessoUsuario montar(String login, Collection<Perfil> lista, String simulacao) {
        Map<Area, Nivel> niveis = new EnumMap<>(Area.class);
        List<String> nomes = new ArrayList<>();
        for (Perfil p : lista) {
            nomes.add(p.getNome());
            p.niveis().forEach((area, nivel) -> niveis.merge(area, nivel, Nivel::maior));
        }
        nomes.sort(String.CASE_INSENSITIVE_ORDER);
        return new AcessoUsuario(login, List.copyOf(nomes), Map.copyOf(niveis),
                lista.stream().anyMatch(Perfil::isAdministradorGeral), simulacao);
    }

    private static boolean semLogin(Authentication a) {
        return a == null || !a.isAuthenticated() || a instanceof AnonymousAuthenticationToken;
    }

    private static List<String> papeis(Authentication a) {
        return a.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(g -> g.startsWith("ROLE_"))
                .map(g -> g.substring("ROLE_".length()).toUpperCase())
                .toList();
    }
}
