package br.gov.sp.defensoria.grp.orcamento.infra;

import br.gov.sp.defensoria.grp.orcamento.dominio.Loa;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LoaRepository extends JpaRepository<Loa, Long> {

    Optional<Loa> findByExercicio(short exercicio);

    boolean existsByExercicio(short exercicio);

    List<Loa> findAllByOrderByExercicioDesc();
}
