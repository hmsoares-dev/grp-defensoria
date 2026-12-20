package br.gov.sp.defensoria.grp.obras.infra;

import br.gov.sp.defensoria.grp.obras.dominio.Medicao;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MedicaoRepository extends JpaRepository<Medicao, Long> {

    List<Medicao> findByObraIdOrderByNumero(Long obraId);

    boolean existsByObraId(Long obraId);
}
