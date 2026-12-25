package br.gov.sp.defensoria.grp.contratos.atas;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface ItemAtaRepository extends JpaRepository<ItemAta, Long> {

    List<ItemAta> findAllByAtaIdOrderByIdAsc(Long ataId);

    List<ItemAta> findAllByAtaIdIn(java.util.Collection<Long> ataIds);

    /** Só o id da ARP, sem carregar o item: serve para travar a ARP antes de ler o item. */
    @Query("SELECT i.ata.id FROM ItemAta i WHERE i.id = :item")
    Optional<Long> ataDoItem(@Param("item") Long itemId);
}
