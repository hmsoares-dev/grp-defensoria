package br.gov.sp.defensoria.grp.obras.infra;

import br.gov.sp.defensoria.grp.obras.dominio.DocumentoAudesp;
import br.gov.sp.defensoria.grp.obras.dominio.EnvioAudesp;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface EnvioAudespRepository extends JpaRepository<EnvioAudesp, Long> {

    @Query("select e from EnvioAudesp e where e.obra.id = :obraId order by e.dataEnvio desc, e.id desc")
    List<EnvioAudesp> daObra(Long obraId);

    boolean existsByObraIdAndDocumentoAndReferencia(Long obraId, DocumentoAudesp documento, String referencia);

    boolean existsByObraId(Long obraId);

    @Query("select e from EnvioAudesp e where e.obra.id in :obraIds and e.documento = :documento and e.referencia = :referencia")
    List<EnvioAudesp> enviados(Collection<Long> obraIds, DocumentoAudesp documento, String referencia);
}
