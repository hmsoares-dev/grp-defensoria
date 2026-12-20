package br.gov.sp.defensoria.grp.imoveis.infra;

import br.gov.sp.defensoria.grp.imoveis.dominio.ItemApoioImovel;
import br.gov.sp.defensoria.grp.imoveis.dominio.TipoApoio;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ItemApoioImovelRepository extends JpaRepository<ItemApoioImovel, Long> {

    List<ItemApoioImovel> findByTipoOrderByDescricao(TipoApoio tipo);

    Optional<ItemApoioImovel> findByTipoAndDescricaoIgnoreCase(TipoApoio tipo, String descricao);

    Optional<ItemApoioImovel> findByTipoAndCodigo(TipoApoio tipo, String codigo);
}
