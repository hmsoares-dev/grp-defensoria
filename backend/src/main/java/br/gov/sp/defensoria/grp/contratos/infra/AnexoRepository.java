package br.gov.sp.defensoria.grp.contratos.infra;

import br.gov.sp.defensoria.grp.contratos.dominio.Anexo;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AnexoRepository extends JpaRepository<Anexo, Long> {

    List<Anexo> findAllByContratoIdOrderByCriadoEmDesc(Long contratoId);

    List<Anexo> findAllByAtaIdOrderByCriadoEmDesc(Long ataId);
    List<Anexo> findAllByDespesaIdOrderByCriadoEmDesc(Long despesaId);
}
