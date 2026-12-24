package br.gov.sp.defensoria.grp.obras.infra;

import br.gov.sp.defensoria.grp.obras.dominio.ParcelaCronograma;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ParcelaCronogramaRepository extends JpaRepository<ParcelaCronograma, Long> {

    List<ParcelaCronograma> findByObraIdOrderByMesAscEtapaAsc(Long obraId);

    /** Uma gravação do cronograma por vez em cada obra. */
    @Query(value = "select id from obras.obra where id = :obraId for update", nativeQuery = true)
    Long travar(Long obraId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from ParcelaCronograma p where p.obraId = :obraId")
    void excluirDaObra(Long obraId);
}
