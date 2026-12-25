package br.gov.sp.defensoria.grp.contratos.infra;

import br.gov.sp.defensoria.grp.contratos.dominio.NotaLancamento;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotaLancamentoRepository extends JpaRepository<NotaLancamento, Long> {

    @Query("SELECT n FROM NotaLancamento n JOIN FETCH n.empenho e WHERE e.contrato.id = :contrato ORDER BY n.data, n.id")
    List<NotaLancamento> doContrato(@Param("contrato") Long contratoId);

    @Query("SELECT n FROM NotaLancamento n JOIN FETCH n.empenho e WHERE e.despesa.id = :despesa ORDER BY n.data, n.id")
    List<NotaLancamento> daDespesa(@Param("despesa") Long despesaId);

    List<NotaLancamento> findAllByEmpenhoId(Long empenhoId);

    List<NotaLancamento> findAllByAtesteId(Long atesteId);

    @Query("""
            SELECT COUNT(n) > 0 FROM NotaLancamento n
            WHERE n.empenho.unidadeGestora.id = :ug AND n.ano = :ano AND n.numero = :numero AND n.id <> :exceto
            """)
    boolean numeroUsado(@Param("ug") Long ugId, @Param("ano") short ano, @Param("numero") String numero,
                        @Param("exceto") Long excetoId);
}
