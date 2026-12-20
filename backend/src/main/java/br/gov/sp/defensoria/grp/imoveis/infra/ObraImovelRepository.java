package br.gov.sp.defensoria.grp.imoveis.infra;

import br.gov.sp.defensoria.grp.imoveis.dominio.ObraImovel;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ObraImovelRepository extends JpaRepository<ObraImovel, Long> {

    List<ObraImovel> findByImovelIdOrderById(Long imovelId);

    List<ObraImovel> findByImovelIdIn(Collection<Long> imovelIds);

    Optional<ObraImovel> findByObraId(Long obraId);
}
