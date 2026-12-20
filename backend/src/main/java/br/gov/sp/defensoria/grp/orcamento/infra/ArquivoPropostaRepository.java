package br.gov.sp.defensoria.grp.orcamento.infra;

import br.gov.sp.defensoria.grp.orcamento.dominio.ArquivoProposta;
import br.gov.sp.defensoria.grp.orcamento.dominio.EtapaProposta;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ArquivoPropostaRepository extends JpaRepository<ArquivoProposta, Long> {

    List<ArquivoProposta> findAllByExercicioAndEtapaOrderByCriadoEmDesc(short exercicio, EtapaProposta etapa);
}
