package br.gov.sp.defensoria.grp.controleinterno.infra;

import br.gov.sp.defensoria.grp.controleinterno.dominio.PrestacaoContas;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface PrestacaoContasRepository extends JpaRepository<PrestacaoContas, Long> {

    @Query("SELECT DISTINCT p FROM PrestacaoContas p JOIN FETCH p.unidadeGestora LEFT JOIN FETCH p.processo LEFT JOIN FETCH p.itens"
            + " ORDER BY p.exercicio DESC, p.id")
    List<PrestacaoContas> todas();

    boolean existsByExercicioAndUnidadeGestoraId(int exercicio, Long unidadeGestoraId);

    @Query("SELECT i.prestacao FROM ItemPrestacao i WHERE i.id = :itemId")
    Optional<PrestacaoContas> doItem(Long itemId);

    boolean existsByProcessoId(Long processoId);
}
