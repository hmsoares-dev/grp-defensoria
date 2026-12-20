package br.gov.sp.defensoria.grp.comum.acesso;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    @Query("select u from Usuario u where lower(u.login) = lower(?1)")
    Optional<Usuario> buscarPorLogin(String login);

    List<Usuario> findAllByOrderByNomeAsc();

    @Query("select count(u) from Usuario u join u.perfis p where p.id = ?1")
    long contarComPerfil(Long perfilId);
}
