package br.gov.sp.defensoria.grp.contratos.infra;

import br.gov.sp.defensoria.grp.contratos.dominio.ProgramacaoDesembolso;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProgramacaoDesembolsoRepository extends JpaRepository<ProgramacaoDesembolso, Long> {

    @Query("""
            SELECT p FROM ProgramacaoDesembolso p JOIN FETCH p.notaLancamento n JOIN FETCH n.empenho e
            WHERE e.contrato.id = :contrato ORDER BY p.data, p.id
            """)
    List<ProgramacaoDesembolso> doContrato(@Param("contrato") Long contratoId);

    @Query("""
            SELECT p FROM ProgramacaoDesembolso p JOIN FETCH p.notaLancamento n JOIN FETCH n.empenho e
            WHERE e.despesa.id = :despesa ORDER BY p.data, p.id
            """)
    List<ProgramacaoDesembolso> daDespesa(@Param("despesa") Long despesaId);

    List<ProgramacaoDesembolso> findAllByNotaLancamentoId(Long notaLancamentoId);

    boolean existsByNotaLancamentoId(Long notaLancamentoId);

    @Query("""
            SELECT COUNT(p) > 0 FROM ProgramacaoDesembolso p
            WHERE p.notaLancamento.empenho.unidadeGestora.id = :ug AND p.ano = :ano AND p.numero = :numero
              AND p.id <> :exceto
            """)
    boolean numeroUsado(@Param("ug") Long ugId, @Param("ano") short ano, @Param("numero") String numero,
                        @Param("exceto") Long excetoId);
}
