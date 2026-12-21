package br.gov.sp.defensoria.grp.orcamento.infra;

import br.gov.sp.defensoria.grp.orcamento.dominio.DotacaoInicial;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DotacaoInicialRepository extends JpaRepository<DotacaoInicial, Long> {

    boolean existsByFonteId(Long fonteId);

    long countByLoaIdAndAlteracaoIsNull(Long loaId);

    java.util.Optional<DotacaoInicial> findFirstByLoaIdAndUnidadeGestoraIdAndFuncaoIdAndSubfuncaoIdAndProgramaIdAndAcaoIdAndNaturezaIdAndFonteIdAndAlteracaoIsNull(
            Long loaId, Long unidadeGestoraId, Long funcaoId, Long subfuncaoId, Long programaId, Long acaoId,
            Long naturezaId, Long fonteId);

    boolean existsByLoaIdAndUnidadeGestoraIdAndFuncaoIdAndSubfuncaoIdAndProgramaIdAndAcaoIdAndNaturezaIdAndFonteId(
            Long loaId, Long unidadeGestoraId, Long funcaoId, Long subfuncaoId, Long programaId, Long acaoId,
            Long naturezaId, Long fonteId);

    @EntityGraph(attributePaths = {"unidadeGestora", "funcao", "subfuncao", "programa", "acao", "natureza"})
    @Query("""
            SELECT d FROM DotacaoInicial d
            WHERE d.loa.id = :loa AND (:ug IS NULL OR d.unidadeGestora.id = :ug)
            ORDER BY d.unidadeGestora.codigo, d.funcao.codigo, d.subfuncao.codigo, d.programa.codigo,
                     d.acao.codigo, d.natureza.codigo, d.fonteId
            """)
    List<DotacaoInicial> daLoa(@Param("loa") Long loaId, @Param("ug") Long unidadeGestoraId);

    @Query("SELECT COALESCE(SUM(d.valor), 0) FROM DotacaoInicial d WHERE d.loa.id = :loa")
    BigDecimal totalDaLoa(@Param("loa") Long loaId);
}
