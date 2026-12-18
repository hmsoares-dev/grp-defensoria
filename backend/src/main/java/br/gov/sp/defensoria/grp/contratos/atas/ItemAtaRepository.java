package br.gov.sp.defensoria.grp.contratos.atas;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface ItemAtaRepository extends JpaRepository<ItemAta, Long> {

    List<ItemAta> findAllByAtaIdOrderByIdAsc(Long ataId);

    List<ItemAta> findAllByAtaIdIn(java.util.Collection<Long> ataIds);
}
