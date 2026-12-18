package br.gov.sp.defensoria.grp.orcamento.infra;

import br.gov.sp.defensoria.grp.orcamento.dominio.ArquivoLoa;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ArquivoLoaRepository extends JpaRepository<ArquivoLoa, Long> {

    List<ArquivoLoa> findAllByLoaIdOrderByCriadoEmDesc(Long loaId);
}
