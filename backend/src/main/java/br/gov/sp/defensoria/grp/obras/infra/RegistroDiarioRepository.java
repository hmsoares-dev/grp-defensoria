package br.gov.sp.defensoria.grp.obras.infra;

import br.gov.sp.defensoria.grp.obras.dominio.RegistroDiario;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RegistroDiarioRepository extends JpaRepository<RegistroDiario, Long> {

    List<RegistroDiario> findByObraIdOrderByDataDesc(Long obraId);

    Optional<RegistroDiario> findByObraIdAndData(Long obraId, LocalDate data);
}
