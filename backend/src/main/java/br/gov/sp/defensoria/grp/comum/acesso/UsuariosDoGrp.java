package br.gov.sp.defensoria.grp.comum.acesso;

import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Consulta aos usuários cadastrados, para os módulos que precisam escolher ou reconhecer uma pessoa. */
@Component
@Transactional(readOnly = true)
public class UsuariosDoGrp {

    private final UsuarioRepository usuarios;

    UsuariosDoGrp(UsuarioRepository usuarios) {
        this.usuarios = usuarios;
    }

    /** Em ordem alfabética. */
    public List<Usuario> ativos() {
        return usuarios.findAllByOrderByNomeAsc().stream().filter(Usuario::isAtivo).toList();
    }

    public Optional<Usuario> doLogin(String login) {
        return usuarios.buscarPorLogin(login);
    }
}
