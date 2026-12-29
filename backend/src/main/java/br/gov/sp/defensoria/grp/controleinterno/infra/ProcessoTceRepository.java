package br.gov.sp.defensoria.grp.controleinterno.infra;

import br.gov.sp.defensoria.grp.controleinterno.dominio.ProcessoTce;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessoTceRepository extends JpaRepository<ProcessoTce, Long> {

    Optional<ProcessoTce> findByNumero(String numero);
}
