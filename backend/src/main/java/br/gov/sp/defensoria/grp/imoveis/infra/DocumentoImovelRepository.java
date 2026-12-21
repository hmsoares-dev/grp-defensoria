package br.gov.sp.defensoria.grp.imoveis.infra;

import br.gov.sp.defensoria.grp.imoveis.dominio.Documento;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DocumentoImovelRepository extends JpaRepository<Documento, Long> {

    List<Documento> findByImovelIdOrderByDataEmissaoDescIdDesc(Long imovelId);

    boolean existsByTipoDocumentoId(Long tipoDocumentoId);
}
