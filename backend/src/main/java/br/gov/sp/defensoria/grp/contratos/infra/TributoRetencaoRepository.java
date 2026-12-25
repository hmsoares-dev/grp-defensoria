package br.gov.sp.defensoria.grp.contratos.infra;

import br.gov.sp.defensoria.grp.contratos.dominio.TributoRetencao;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TributoRetencaoRepository extends JpaRepository<TributoRetencao, Long> {

    List<TributoRetencao> findAllByOrderByNomeAsc();

    boolean existsByNomeIgnoreCaseAndIdNot(String nome, Long id);
}
