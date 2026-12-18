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

    List<Pagamento> findAllByProgramacaoDesembolsoId(Long programacaoDesembolsoId);

    boolean existsByProgramacaoDesembolsoId(Long programacaoDesembolsoId);
}
