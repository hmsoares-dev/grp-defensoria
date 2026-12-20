package br.gov.sp.defensoria.grp.imoveis.infra;

import br.gov.sp.defensoria.grp.imoveis.dominio.Servico;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ServicoRepository extends JpaRepository<Servico, Long> {

    List<Servico> findByImovelIdOrderById(Long imovelId);

    boolean existsByTipoServicoId(Long tipoServicoId);
}
