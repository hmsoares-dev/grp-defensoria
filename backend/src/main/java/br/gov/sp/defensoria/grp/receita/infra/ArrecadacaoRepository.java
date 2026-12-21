package br.gov.sp.defensoria.grp.receita.infra;

import br.gov.sp.defensoria.grp.receita.dominio.Arrecadacao;
import br.gov.sp.defensoria.grp.receita.dominio.SituacaoArrecadacao;
import br.gov.sp.defensoria.grp.receita.dominio.TipoDocumento;
import java.util.Collection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface ArrecadacaoRepository extends JpaRepository<Arrecadacao, Long>, JpaSpecificationExecutor<Arrecadacao> {

    boolean existsByNaturezaId(Long naturezaId);

    boolean existsByFonteId(Long fonteId);

    boolean existsByUnidadeGestoraIdAndTipoDocumentoAndNumeroDocumentoAndSituacaoNotIn(
            Long unidadeGestoraId, TipoDocumento tipo, String numero, Collection<SituacaoArrecadacao> situacoes);
}
