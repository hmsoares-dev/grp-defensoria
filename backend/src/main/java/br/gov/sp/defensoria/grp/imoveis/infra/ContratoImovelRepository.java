package br.gov.sp.defensoria.grp.imoveis.infra;

import br.gov.sp.defensoria.grp.imoveis.dominio.ContratoImovel;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ContratoImovelRepository extends JpaRepository<ContratoImovel, Long> {

    List<ContratoImovel> findByImovelIdOrderById(Long imovelId);

    List<ContratoImovel> findByImovelIdIn(Collection<Long> imovelIds);

    List<ContratoImovel> findByContratoId(Long contratoId);

    Optional<ContratoImovel> findByImovelIdAndContratoId(Long imovelId, Long contratoId);

    boolean existsByTipoContratoId(Long tipoContratoId);
}
