package br.gov.sp.defensoria.grp.frota.infra;

import br.gov.sp.defensoria.grp.frota.dominio.Manutencao;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ManutencaoRepository extends JpaRepository<Manutencao, Long> {

    List<Manutencao> findAllByOrderByDataEntradaDescIdDesc();

    List<Manutencao> findByVeiculoIdOrderByDataEntradaDescIdDesc(Long veiculoId);
}
