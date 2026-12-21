package br.gov.sp.defensoria.grp.imoveis.infra;

import br.gov.sp.defensoria.grp.imoveis.dominio.Fatura;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FaturaRepository extends JpaRepository<Fatura, Long> {

    List<Fatura> findByServicoIdInOrderByAnoDescMesDesc(Collection<Long> servicoIds);

    Optional<Fatura> findByServicoIdAndAnoAndMes(Long servicoId, short ano, short mes);

    boolean existsByServicoId(Long servicoId);
}
