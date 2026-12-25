package br.gov.sp.defensoria.grp.contratos.infra;

import br.gov.sp.defensoria.grp.contratos.dominio.Pagamento;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PagamentoRepository extends JpaRepository<Pagamento, Long> {

    @Query("""
            SELECT g FROM Pagamento g JOIN FETCH g.programacaoDesembolso p JOIN FETCH p.notaLancamento n
            JOIN FETCH n.empenho e WHERE e.contrato.id = :contrato ORDER BY g.dataPagamento, g.id
            """)
    List<Pagamento> doContrato(@Param("contrato") Long contratoId);

    @Query("""
            SELECT g FROM Pagamento g JOIN FETCH g.programacaoDesembolso p JOIN FETCH p.notaLancamento n
            JOIN FETCH n.empenho e WHERE e.despesa.id = :despesa ORDER BY g.dataPagamento, g.id
            """)
    List<Pagamento> daDespesa(@Param("despesa") Long despesaId);

    List<Pagamento> findAllByProgramacaoDesembolsoId(Long programacaoDesembolsoId);

    boolean existsByProgramacaoDesembolsoId(Long programacaoDesembolsoId);

    List<Pagamento> findAllByAtesteId(Long atesteId);

    boolean existsByAtesteId(Long atesteId);

    /** Se a fatura tem valor pago; pagamento todo estornado não conta. */
    @Query("SELECT COUNT(g) > 0 FROM Pagamento g WHERE g.atesteId = :ateste AND g.valorPago > 0")
    boolean atestePago(@Param("ateste") Long atesteId);
}
