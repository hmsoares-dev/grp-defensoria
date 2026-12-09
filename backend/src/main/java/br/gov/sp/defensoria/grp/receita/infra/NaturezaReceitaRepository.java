package br.gov.sp.defensoria.grp.receita.infra;

import br.gov.sp.defensoria.grp.receita.dominio.NaturezaReceita;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NaturezaReceitaRepository extends JpaRepository<NaturezaReceita, Long> {

    List<NaturezaReceita> findAllByOrderByCodigoAsc();

    boolean existsByCodigo(String codigo);
}
