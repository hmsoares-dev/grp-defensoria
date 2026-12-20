package br.gov.sp.defensoria.grp.frota.infra;

import br.gov.sp.defensoria.grp.frota.dominio.Empresa;
import br.gov.sp.defensoria.grp.frota.dominio.Servico;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EmpresaRepository extends JpaRepository<Empresa, Long> {

    List<Empresa> findAllByOrderByServicoAscNomeAsc();

    Optional<Empresa> findByServicoAndNomeIgnoreCase(Servico servico, String nome);

    List<Empresa> findByServicoAndAtivaTrueOrderByNome(Servico servico);
}
