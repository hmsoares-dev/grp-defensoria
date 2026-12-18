package br.gov.sp.defensoria.grp.contratos.infra;

import br.gov.sp.defensoria.grp.contratos.dominio.Aditivo;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AditivoRepository extends JpaRepository<Aditivo, Long> {

    List<Aditivo> findAllByContratoIdOrderByCriadoEmAscIdAsc(Long contratoId);
}
