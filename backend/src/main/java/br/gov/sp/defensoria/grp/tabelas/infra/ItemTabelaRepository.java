package br.gov.sp.defensoria.grp.tabelas.infra;

import br.gov.sp.defensoria.grp.tabelas.dominio.ItemTabela;
import br.gov.sp.defensoria.grp.tabelas.dominio.TipoTabela;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ItemTabelaRepository extends JpaRepository<ItemTabela, Long> {

    List<ItemTabela> findAllByTipoOrderByDescricaoAsc(TipoTabela tipo);
}
