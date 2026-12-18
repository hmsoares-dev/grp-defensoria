package br.gov.sp.defensoria.grp.contratos.atas;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface PedidoAtaRepository extends JpaRepository<PedidoAta, Long> {

    List<PedidoAta> findAllByAtaIdOrderByDataPedidoDescIdDesc(Long ataId);

    /** Quantidade já pedida de cada item: [id do item, soma das quantidades]. */
    @Query("""
            select l.item.id, sum(l.quantidade) from PedidoAta p join p.itens l
            where l.item.id in :itemIds group by l.item.id
            """)
    List<Object[]> consumidoPorItem(Collection<Long> itemIds);

    @Query("select count(p) > 0 from PedidoAta p join p.itens l where l.item.id = :itemId")
    boolean existsPedidoDoItem(Long itemId);

    /** Valor total pedido por ARP: [id da ARP, soma]. */
    @Query("""
            select p.ata.id, sum(l.quantidade * l.valorUnitario) from PedidoAta p join p.itens l
            where p.ata.id in :ataIds group by p.ata.id
            """)
    List<Object[]> valorPedidoPorAta(Collection<Long> ataIds);

    static java.util.Map<Long, BigDecimal> mapa(List<Object[]> linhas) {
        java.util.Map<Long, BigDecimal> m = new java.util.HashMap<>();
        for (Object[] l : linhas) {
            m.put((Long) l[0], (BigDecimal) l[1]);
        }
        return m;
    }
}
