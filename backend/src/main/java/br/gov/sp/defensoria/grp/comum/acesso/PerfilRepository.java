package br.gov.sp.defensoria.grp.comum.acesso;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface PerfilRepository extends JpaRepository<Perfil, Long> {

    List<Perfil> findAllByOrderByNomeAsc();

    List<Perfil> findByCodigoIn(Collection<String> codigos);

    @Query("select p from Perfil p where lower(p.nome) = lower(?1)")
    Optional<Perfil> buscarPorNome(String nome);

    Optional<Perfil> findByCodigo(String codigo);

    Optional<Perfil> findByAdministradorGeralTrue();
}
