package br.gov.sp.defensoria.grp.comum.regras;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface ItemListaRepository extends JpaRepository<ItemLista, Long> {

    List<ItemLista> findAllByOrderByInicioDesc();

    List<ItemLista> findAllByListaOrderByInicioDesc(ListaSistema lista);
}
