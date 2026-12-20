package br.gov.sp.defensoria.grp.obras.infra;

import br.gov.sp.defensoria.grp.obras.dominio.Obra;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ObraRepository extends JpaRepository<Obra, Long> {

    boolean existsByContratoId(Long contratoId);

    Optional<Obra> findByContratoId(Long contratoId);
}
