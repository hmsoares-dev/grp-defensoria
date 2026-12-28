package br.gov.sp.defensoria.grp.unidades.infra;

import br.gov.sp.defensoria.grp.unidades.dominio.UnidadeDefensoria;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface UnidadeDefensoriaRepository extends JpaRepository<UnidadeDefensoria, Long> {

    @Query("SELECT DISTINCT u FROM UnidadeDefensoria u JOIN FETCH u.periodos")
    List<UnidadeDefensoria> todasComPeriodos();

    boolean existsByCodigo(String codigo);
}
