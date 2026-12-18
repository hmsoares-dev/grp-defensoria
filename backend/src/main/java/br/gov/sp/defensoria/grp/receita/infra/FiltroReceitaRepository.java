package br.gov.sp.defensoria.grp.receita.infra;

import br.gov.sp.defensoria.grp.receita.dominio.FiltroReceita;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FiltroReceitaRepository extends JpaRepository<FiltroReceita, Long> {

    List<FiltroReceita> findAllByOrderByNomeAsc();

    Optional<FiltroReceita> findByNomeIgnoreCase(String nome);
}
