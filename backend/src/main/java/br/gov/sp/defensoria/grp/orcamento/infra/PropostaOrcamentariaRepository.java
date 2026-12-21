package br.gov.sp.defensoria.grp.orcamento.infra;

import br.gov.sp.defensoria.grp.orcamento.dominio.PropostaOrcamentaria;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PropostaOrcamentariaRepository extends JpaRepository<PropostaOrcamentaria, Long> {

    boolean existsByFonteId(Long fonteId);

    @EntityGraph(attributePaths = {"unidadeGestora", "funcao", "subfuncao", "programa", "acao", "natureza"})
    List<PropostaOrcamentaria> findAllByExercicio(short exercicio);

    Optional<PropostaOrcamentaria> findByExercicioAndUnidadeGestoraIdAndFuncaoIdAndSubfuncaoIdAndProgramaIdAndAcaoIdAndNaturezaIdAndFonteId(
            short exercicio, Long unidadeGestoraId, Long funcaoId, Long subfuncaoId, Long programaId, Long acaoId,
            Long naturezaId, Long fonteId);
}
