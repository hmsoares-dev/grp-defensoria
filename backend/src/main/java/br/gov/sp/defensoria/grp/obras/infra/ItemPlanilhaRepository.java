package br.gov.sp.defensoria.grp.obras.infra;

import br.gov.sp.defensoria.grp.obras.dominio.ItemPlanilha;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ItemPlanilhaRepository extends JpaRepository<ItemPlanilha, Long> {

    List<ItemPlanilha> findByObraIdOrderByOrdem(Long obraId);

    boolean existsByObraId(Long obraId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from ItemPlanilha i where i.obraId = :obraId")
    void excluirDaObra(Long obraId);
}
