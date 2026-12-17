package br.gov.sp.defensoria.grp.comum.usuario;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Dados do usuário logado para a tela inicial: perfis, módulos a que tem acesso e
 * as informações e atalhos que ele fixou. Cada usuário só lê e altera a própria tela.
 */
@RestController
@RequestMapping("/api/v1/usuario-atual")
class UsuarioAtualController {

    /** Sem login (perfil "local" de desenvolvimento) o usuário é tratado como Administrador. */
    static final String LOGIN_LOCAL = "local";

    private final PreferenciaTelaInicialRepository repositorio;

    UsuarioAtualController(PreferenciaTelaInicialRepository repositorio) {
        this.repositorio = repositorio;
    }

    record ModuloDto(String chave, String nome) {
    }

    record TelaInicialDto(boolean personalizada, List<String> cartoes, List<String> atalhos) {
    }

    record UsuarioDto(String login, Set<String> perfis, List<ModuloDto> modulos, TelaInicialDto telaInicial) {
    }

    private static final String ITEM = "^[a-z]+\\.[a-z0-9-]{1,60}$";
    private static final String MENSAGEM_ITEM = "Item da tela inicial inválido";

    record TelaInicialRequest(
            @NotNull(message = "Informe as informações fixadas")
            @Size(max = 30, message = "Fixe no máximo 30 informações")
            List<@NotNull @Pattern(regexp = ITEM, message = MENSAGEM_ITEM) String> cartoes,
            @NotNull(message = "Informe os atalhos fixados")
            @Size(max = 30, message = "Fixe no máximo 30 atalhos")
            List<@NotNull @Pattern(regexp = ITEM, message = MENSAGEM_ITEM) String> atalhos) {
    }

    @GetMapping
    @Transactional(readOnly = true)
    UsuarioDto consultar(Authentication autenticacao) {
        return montar(autenticacao, repositorio.findById(login(autenticacao)).orElse(null));
    }

    @PutMapping("/tela-inicial")
    @Transactional
    UsuarioDto salvarTelaInicial(Authentication autenticacao, @Valid @RequestBody TelaInicialRequest r) {
        Set<String> acessiveis = chavesAcessiveis(perfis(autenticacao));
        String login = login(autenticacao);
        PreferenciaTelaInicial p = repositorio.findById(login).orElseGet(() -> new PreferenciaTelaInicial(login));
        p.definir(filtrar(r.cartoes(), acessiveis), filtrar(r.atalhos(), acessiveis));
        return montar(autenticacao, repositorio.save(p));
    }

    private UsuarioDto montar(Authentication autenticacao, PreferenciaTelaInicial p) {
        Set<String> perfis = perfis(autenticacao);
        Set<String> acessiveis = chavesAcessiveis(perfis);
        List<ModuloDto> modulos = Arrays.stream(Modulo.values())
                .filter(m -> m.acessivelPor(perfis))
                .map(m -> new ModuloDto(m.chave(), m.nome()))
                .toList();
        TelaInicialDto tela = p == null
                ? new TelaInicialDto(false, List.of(), List.of())
                : new TelaInicialDto(true, filtrar(p.cartoes(), acessiveis), filtrar(p.atalhos(), acessiveis));
        return new UsuarioDto(login(autenticacao), perfis, modulos, tela);
    }

    /** Mantém só itens de módulos que o perfil enxerga, sem repetição e na ordem recebida. */
    private static List<String> filtrar(List<String> itens, Set<String> modulosAcessiveis) {
        return new LinkedHashSet<>(itens).stream()
                .filter(i -> modulosAcessiveis.contains(i.substring(0, i.indexOf('.'))))
                .toList();
    }

    private static Set<String> chavesAcessiveis(Set<String> perfis) {
        Set<String> chaves = new TreeSet<>();
        for (Modulo m : Modulo.values()) {
            if (m.acessivelPor(perfis)) {
                chaves.add(m.chave());
            }
        }
        return chaves;
    }

    private static boolean semLogin(Authentication a) {
        return a == null || a.getAuthorities().stream().noneMatch(g -> g.getAuthority().startsWith("ROLE_"));
    }

    private static String login(Authentication a) {
        return semLogin(a) ? LOGIN_LOCAL : a.getName();
    }

    private static Set<String> perfis(Authentication a) {
        if (semLogin(a)) {
            // Só acontece no perfil "local": nos demais a SegurancaConfig exige um perfil do GRP.
            return Set.of("ADMINISTRADOR");
        }
        Set<String> perfis = new TreeSet<>();
        for (GrantedAuthority g : a.getAuthorities()) {
            if (g.getAuthority().startsWith("ROLE_")) {
                perfis.add(g.getAuthority().substring("ROLE_".length()));
            }
        }
        return perfis;
    }
}
