package br.gov.sp.defensoria.grp.orcamento.infra;

import br.gov.sp.defensoria.grp.orcamento.dominio.ClassificacaoDespesa;
import br.gov.sp.defensoria.grp.orcamento.dominio.TipoClassificacaoDespesa;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClassificacaoDespesaRepository extends JpaRepository<ClassificacaoDespesa, Long> {

    List<ClassificacaoDespesa> findAllByTipoOrderByCodigoAsc(TipoClassificacaoDespesa tipo);

    java.util.Optional<ClassificacaoDespesa> findByTipoAndCodigo(TipoClassificacaoDespesa tipo, String codigo);

    boolean existsByTipoAndCodigo(TipoClassificacaoDespesa tipo, String codigo);
}
