package br.gov.sp.defensoria.grp.comum.api;

import java.util.List;
import org.springframework.core.env.Environment;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Quem está usando o sistema e seus perfis, para a tela mostrar só o que o perfil permite. */
@RestController
@RequestMapping("/api/v1/usuario-atual")
class UsuarioController {

    private final Environment ambiente;

    UsuarioController(Environment ambiente) {
        this.ambiente = ambiente;
    }

    record UsuarioDto(String login, List<String> perfis) {
    }

    @GetMapping
    UsuarioDto atual(Authentication autenticacao) {
        if (autenticacao == null || autenticacao instanceof AnonymousAuthenticationToken) {
            // Perfil "local" (sem login): quem usa a máquina tem todos os perfis
            return ambiente.matchesProfiles("local")
                    ? new UsuarioDto("local", List.of("CONSULTA", "OPERADOR", "GESTOR", "ADMINISTRADOR"))
                    : new UsuarioDto("anonimo", List.of());
        }
        List<String> perfis = autenticacao.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(a -> a.startsWith("ROLE_"))
                .map(a -> a.substring(5))
                .sorted()
                .toList();
        return new UsuarioDto(autenticacao.getName(), perfis);
    }
}
