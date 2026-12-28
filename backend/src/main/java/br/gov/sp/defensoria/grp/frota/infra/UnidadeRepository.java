package br.gov.sp.defensoria.grp.frota.infra;

import br.gov.sp.defensoria.grp.frota.dominio.Unidade;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UnidadeRepository extends JpaRepository<Unidade, Long> {

    List<Unidade> findAllByOrderByNome();

    Optional<Unidade> findByUnidadeDefensoriaId(Long unidadeDefensoriaId);
}
