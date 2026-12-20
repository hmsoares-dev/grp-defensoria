package br.gov.sp.defensoria.grp.imoveis.infra;

import br.gov.sp.defensoria.grp.imoveis.dominio.Gasto;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GastoRepository extends JpaRepository<Gasto, Long> {

    List<Gasto> findByImovelIdOrderByDataGastoDescIdDesc(Long imovelId);

    List<Gasto> findAllByOrderByDataGastoDesc();

    boolean existsByCategoriaId(Long categoriaId);
}
