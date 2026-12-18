package br.gov.sp.defensoria.grp.contratos.infra;

import br.gov.sp.defensoria.grp.contratos.dominio.ItemApoio;
import br.gov.sp.defensoria.grp.contratos.dominio.TipoItemApoio;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ItemApoioRepository extends JpaRepository<ItemApoio, Long> {

    List<ItemApoio> findAllByTipoOrderByDescricaoAsc(TipoItemApoio tipo);

    boolean existsByTipoAndDescricaoIgnoreCase(TipoItemApoio tipo, String descricao);

    boolean existsByTipoAndDescricaoIgnoreCaseAndIdNot(TipoItemApoio tipo, String descricao, Long id);
}
