package br.gov.sp.defensoria.grp.comum;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UnidadeGestoraRepository extends JpaRepository<UnidadeGestora, Long> {

    List<UnidadeGestora> findAllByAtivaTrueOrderByCodigoAsc();

    List<UnidadeGestora> findAllByOrderByCodigoAsc();

    boolean existsByCodigo(String codigo);
}
