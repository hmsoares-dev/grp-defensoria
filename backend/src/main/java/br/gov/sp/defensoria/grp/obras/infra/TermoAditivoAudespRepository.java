package br.gov.sp.defensoria.grp.obras.infra;

import br.gov.sp.defensoria.grp.obras.dominio.TermoAditivoAudesp;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TermoAditivoAudespRepository extends JpaRepository<TermoAditivoAudesp, Long> {

    List<TermoAditivoAudesp> findByObraId(Long obraId);

    Optional<TermoAditivoAudesp> findByAditivoId(Long aditivoId);
}
