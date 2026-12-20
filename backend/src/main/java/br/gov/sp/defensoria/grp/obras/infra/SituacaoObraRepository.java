package br.gov.sp.defensoria.grp.obras.infra;

import br.gov.sp.defensoria.grp.obras.dominio.SituacaoObra;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface SituacaoObraRepository extends JpaRepository<SituacaoObra, Long> {

    /** Histórico da obra, da mais recente para a mais antiga. */
    @Query("select s from SituacaoObra s where s.obra.id = :obraId order by s.dataSituacao desc, s.id desc")
    List<SituacaoObra> historico(Long obraId);

    @Query("select s from SituacaoObra s where s.obra.id in :obraIds order by s.dataSituacao desc, s.id desc")
    List<SituacaoObra> historicos(Collection<Long> obraIds);
}
