package br.gov.sp.defensoria.grp.comum.usuario;

import br.gov.sp.defensoria.grp.comum.acesso.AcessoUsuario;
import br.gov.sp.defensoria.grp.comum.acesso.Area;
import br.gov.sp.defensoria.grp.comum.acesso.Nivel;
import br.gov.sp.defensoria.grp.comum.acesso.ServicoAcesso;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Dados do usuário logado para a tela inicial e o menu: perfis, módulos que enxerga, nível em cada
 * módulo/tarefa e as informações e atalhos que ele fixou. Cada usuário só lê e altera a própria tela.
 */
@RestController
@RequestMapping("/api/v1/usuario-atual")
class UsuarioAtualController {

    private final PreferenciaTelaInicialRepository repositorio;
    private final ServicoAcesso servicoAcesso;

    UsuarioAtualController(PreferenciaTelaInicialRepository repositorio, ServicoAcesso servicoAcesso) {
        this.repositorio = repositorio;
        this.servicoAcesso = servicoAcesso;
    }

    record ModuloDto(String chave, String nome) {
    }

    record TelaInicialDto(boolean personalizada, List<String> cartoes, List<String> atalhos) {
    }

    /**
     * @param acessos nível em cada módulo ou tarefa (chave da área); sem chave = sem acesso
     * @param administradorGeral se passa por cima das travas do GRP, com justificativa
     * @param simulacao nome do perfil simulado no ambiente local, ou null
     * @param simulacaoDisponivel se o Administrador pode simular perfis (só no computador local, sem login)
     */
    record UsuarioDto(String login, List<String> perfis, List<ModuloDto> modulos, Map<String, Nivel> acessos,
            boolean administradorGeral, String simulacao, boolean simulacaoDisponivel, TelaInicialDto telaInicial) {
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
    UsuarioDto consultar(Authentication autenticacao, HttpServletRequest requisicao) {
        AcessoUsuario acesso = servicoAcesso.acessoDe(autenticacao, requisicao);
        return montar(acesso, repositorio.findById(acesso.login()).orElse(null), servicoAcesso.simulacaoDisponivel());
    }

    @PutMapping("/tela-inicial")
    @Transactional
    UsuarioDto salvarTelaInicial(Authentication autenticacao, HttpServletRequest requisicao,
            @Valid @RequestBody TelaInicialRequest r) {
        AcessoUsuario acesso = servicoAcesso.acessoDe(autenticacao, requisicao);
        Set<String> acessiveis = chavesAcessiveis(acesso);
        String login = acesso.login();
        PreferenciaTelaInicial p = repositorio.findById(login).orElseGet(() -> new PreferenciaTelaInicial(login));
        p.definir(filtrar(r.cartoes(), acessiveis), filtrar(r.atalhos(), acessiveis));
        return montar(acesso, repositorio.save(p), servicoAcesso.simulacaoDisponivel());
    }

    private static UsuarioDto montar(AcessoUsuario acesso, PreferenciaTelaInicial p, boolean simulacaoDisponivel) {
        Set<String> acessiveis = chavesAcessiveis(acesso);
        List<ModuloDto> modulos = Area.modulos().stream()
                .filter(acesso::enxerga)
                .map(m -> new ModuloDto(m.chave(), m.nome()))
                .toList();
        Map<String, Nivel> acessos = new TreeMap<>();
        acesso.niveis().forEach((area, nivel) -> acessos.put(area.chave(), nivel));
        TelaInicialDto tela = p == null
                ? new TelaInicialDto(false, List.of(), List.of())
                : new TelaInicialDto(true, filtrar(p.cartoes(), acessiveis), filtrar(p.atalhos(), acessiveis));
        return new UsuarioDto(acesso.login(), acesso.perfis(), modulos, acessos, acesso.administradorGeral(),
                acesso.simulacao(), simulacaoDisponivel, tela);
    }

    /** Mantém só itens de módulos que o usuário enxerga, sem repetição e na ordem recebida. */
    private static List<String> filtrar(List<String> itens, Set<String> modulosAcessiveis) {
        return new LinkedHashSet<>(itens).stream()
                .filter(i -> modulosAcessiveis.contains(i.substring(0, i.indexOf('.'))))
                .toList();
    }

    private static Set<String> chavesAcessiveis(AcessoUsuario acesso) {
        Set<String> chaves = new TreeSet<>();
        for (Area m : Area.modulos()) {
            if (acesso.enxerga(m)) {
                chaves.add(m.chave());
            }
        }
        return chaves;
    }
}
