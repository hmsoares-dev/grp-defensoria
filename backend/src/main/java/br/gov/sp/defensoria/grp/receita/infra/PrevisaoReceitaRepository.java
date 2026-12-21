package br.gov.sp.defensoria.grp.receita.infra;

import br.gov.sp.defensoria.grp.receita.dominio.PrevisaoReceita;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PrevisaoReceitaRepository extends JpaRepository<PrevisaoReceita, Long> {

    boolean existsByNaturezaId(Long naturezaId);

    boolean existsByFonteId(Long fonteId);

    boolean existsByUnidadeGestoraIdAndExercicioAndNaturezaIdAndFonteId(
            Long unidadeGestoraId, short exercicio, Long naturezaId, Long fonteId);

    /** Busca a previsão travando a versão: duas revisões simultâneas não recebem o mesmo número. */
    @Lock(LockModeType.OPTIMISTIC_FORCE_INCREMENT)
    @Query("SELECT p FROM PrevisaoReceita p WHERE p.id = :id")
    Optional<PrevisaoReceita> buscarParaRevisar(@Param("id") Long id);

    @EntityGraph(attributePaths = {"unidadeGestora", "natureza", "fonte"})
    @Query("""
            SELECT p FROM PrevisaoReceita p
            WHERE p.exercicio = :exercicio AND (:ug IS NULL OR p.unidadeGestora.id = :ug)
            ORDER BY p.unidadeGestora.codigo, p.natureza.codigo, p.fonte.codigo
            """)
    List<PrevisaoReceita> doExercicio(@Param("exercicio") short exercicio, @Param("ug") Long unidadeGestoraId);
}
