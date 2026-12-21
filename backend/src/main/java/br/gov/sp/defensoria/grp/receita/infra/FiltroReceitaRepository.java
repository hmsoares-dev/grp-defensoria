package br.gov.sp.defensoria.grp.receita.infra;

import br.gov.sp.defensoria.grp.receita.dominio.FiltroReceita;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FiltroReceitaRepository extends JpaRepository<FiltroReceita, Long> {

    List<FiltroReceita> findAllByOrderByNomeAsc();

    @Query("SELECT f.nome FROM FiltroReceita f JOIN f.pares p WHERE p.fonteId = :fonte GROUP BY f.nome ORDER BY f.nome")
    List<String> nomesComFonte(@Param("fonte") Long fonteId);

    @Query("SELECT f.nome FROM FiltroReceita f JOIN f.pares p WHERE p.naturezaId = :natureza GROUP BY f.nome ORDER BY f.nome")
    List<String> nomesComNatureza(@Param("natureza") Long naturezaId);

    Optional<FiltroReceita> findByNomeIgnoreCase(String nome);
}
