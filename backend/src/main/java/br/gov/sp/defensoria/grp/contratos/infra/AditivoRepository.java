package br.gov.sp.defensoria.grp.contratos.infra;

import br.gov.sp.defensoria.grp.contratos.dominio.Aditivo;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AditivoRepository extends JpaRepository<Aditivo, Long> {

    List<Aditivo> findAllByContratoIdOrderByCriadoEmAscIdAsc(Long contratoId);

    /** Aditivos que trouxeram garantia, para o aviso de vencimento de vários contratos de uma vez. */
    List<Aditivo> findAllByContratoIdInAndComGarantiaTrue(Collection<Long> contratoIds);
}
