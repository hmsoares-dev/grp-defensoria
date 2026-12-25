package br.gov.sp.defensoria.grp.contratos.infra;

import br.gov.sp.defensoria.grp.contratos.dominio.MovimentoExecucao;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MovimentoExecucaoRepository extends JpaRepository<MovimentoExecucao, Long> {

    List<MovimentoExecucao> findAllByContratoIdOrderByDataAscIdAsc(Long contratoId);

    List<MovimentoExecucao> findAllByDespesaIdOrderByDataAscIdAsc(Long despesaId);

    List<MovimentoExecucao> findAllByEmpenhoId(Long empenhoId);

    List<MovimentoExecucao> findAllByNotaLancamentoId(Long notaLancamentoId);

    List<MovimentoExecucao> findAllByProgramacaoDesembolsoId(Long programacaoDesembolsoId);

    List<MovimentoExecucao> findAllByPagamentoId(Long pagamentoId);
}
