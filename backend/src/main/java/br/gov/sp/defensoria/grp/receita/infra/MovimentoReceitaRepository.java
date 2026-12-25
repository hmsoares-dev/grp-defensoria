package br.gov.sp.defensoria.grp.receita.infra;

import br.gov.sp.defensoria.grp.receita.dominio.MovimentoReceita;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface MovimentoReceitaRepository
        extends JpaRepository<MovimentoReceita, Long>, JpaSpecificationExecutor<MovimentoReceita> {

    List<MovimentoReceita> findAllByArrecadacaoIdOrderByDataAscIdAsc(Long arrecadacaoId);

    boolean existsByArrecadacaoIdAndTipoNot(Long arrecadacaoId, MovimentoReceita.Tipo tipo);
}
