package br.gov.sp.defensoria.grp.contratos.infra;

import br.gov.sp.defensoria.grp.contratos.dominio.Empenho;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EmpenhoRepository extends JpaRepository<Empenho, Long> {

    List<Empenho> findAllByContratoIdOrderByAnoAscNumeroAsc(Long contratoId);

    List<Empenho> findAllByDespesaIdOrderByAnoAscNumeroAsc(Long despesaId);

    /** Total empenhado em cada despesa sem contrato (pesquisa). */
    @Query("SELECT e.despesa.id, SUM(e.valor) FROM Empenho e WHERE e.despesa.id IN :ids GROUP BY e.despesa.id")
    List<Object[]> empenhadoPorDespesa(@Param("ids") Collection<Long> ids);

    boolean existsByUnidadeGestoraIdAndAnoAndNumero(Long unidadeGestoraId, short ano, String numero);

    boolean existsByUnidadeGestoraIdAndAnoAndNumeroAndIdNot(Long unidadeGestoraId, short ano, String numero, Long id);

    /** Total empenhado em cada dotação (todos os contratos). */
    @Query("SELECT e.dotacaoId, SUM(e.valor) FROM Empenho e WHERE e.dotacaoId IN :ids GROUP BY e.dotacaoId")
    List<Object[]> empenhadoPorDotacao(@Param("ids") Collection<Long> ids);

    @Query("SELECT COALESCE(SUM(e.valor), 0) FROM Empenho e WHERE e.dotacaoId = :dotacao AND e.id <> :exceto")
    BigDecimal empenhadoNaDotacao(@Param("dotacao") Long dotacaoId, @Param("exceto") Long excetoEmpenhoId);
}
