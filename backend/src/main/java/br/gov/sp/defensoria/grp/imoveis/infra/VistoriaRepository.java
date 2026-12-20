package br.gov.sp.defensoria.grp.imoveis.infra;

import br.gov.sp.defensoria.grp.imoveis.dominio.Vistoria;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VistoriaRepository extends JpaRepository<Vistoria, Long> {

    List<Vistoria> findByImovelIdOrderByDataVistoriaDescIdDesc(Long imovelId);

    List<Vistoria> findAllByOrderByDataVistoriaDescIdDesc();
}
