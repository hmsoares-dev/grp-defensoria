package br.gov.sp.defensoria.grp.obras.infra;

import br.gov.sp.defensoria.grp.obras.dominio.Recebimento;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RecebimentoRepository extends JpaRepository<Recebimento, Long> {

    List<Recebimento> findByObraId(Long obraId);

    List<Recebimento> findByObraIdIn(List<Long> obraIds);

    Optional<Recebimento> findByObraIdAndTipo(Long obraId, Recebimento.Tipo tipo);
}
