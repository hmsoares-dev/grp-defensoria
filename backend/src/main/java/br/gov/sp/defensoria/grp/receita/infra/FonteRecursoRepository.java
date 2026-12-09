package br.gov.sp.defensoria.grp.receita.infra;

import br.gov.sp.defensoria.grp.receita.dominio.FonteRecurso;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FonteRecursoRepository extends JpaRepository<FonteRecurso, Long> {

    List<FonteRecurso> findAllByOrderByCodigoAsc();

    boolean existsByCodigo(String codigo);
}
