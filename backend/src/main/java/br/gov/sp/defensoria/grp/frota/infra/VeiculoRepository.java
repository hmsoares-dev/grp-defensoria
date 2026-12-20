package br.gov.sp.defensoria.grp.frota.infra;

import br.gov.sp.defensoria.grp.frota.dominio.Veiculo;
import br.gov.sp.defensoria.grp.frota.dominio.Veiculo.Propriedade;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VeiculoRepository extends JpaRepository<Veiculo, Long> {

    List<Veiculo> findAllByOrderByPlaca();

    Optional<Veiculo> findByPlaca(String placa);

    List<Veiculo> findByUnidadeIdAndPropriedadeAndAtivoTrueOrderByPlaca(Long unidadeId, Propriedade propriedade);
}
