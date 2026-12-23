package br.gov.sp.defensoria.grp.receita.infra;

import br.gov.sp.defensoria.grp.receita.dominio.Arrecadacao;
import br.gov.sp.defensoria.grp.receita.dominio.SituacaoArrecadacao;
import br.gov.sp.defensoria.grp.receita.dominio.TipoDocumento;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ArrecadacaoRepository extends JpaRepository<Arrecadacao, Long>, JpaSpecificationExecutor<Arrecadacao> {

    boolean existsByNaturezaId(Long naturezaId);

    boolean existsByFonteId(Long fonteId);

    boolean existsByUnidadeGestoraIdAndExercicioAndTipoDocumentoAndNumeroDocumentoAndSituacaoIn(
            Long unidadeGestoraId, short exercicio, TipoDocumento tipo, String numero, Collection<SituacaoArrecadacao> situacoes);

    /**
     * Receitas válidas com a mesma UG, data, natureza, fonte e valor. Com número de documento, só interessam as
     * que não têm número: dois documentos com números diferentes são lançamentos diferentes.
     */
    @Query("""
            SELECT COUNT(a) > 0 FROM Arrecadacao a
            WHERE a.unidadeGestora.id = :ug AND a.dataCredito = :data AND a.natureza.id = :natureza
              AND a.fonte.id = :fonte AND a.valor = :valor AND a.situacao IN :situacoes
              AND (:comNumero = FALSE OR a.numeroDocumento IS NULL)
            """)
    boolean existeParecida(@Param("ug") Long unidadeGestoraId, @Param("data") LocalDate dataCredito,
                           @Param("natureza") Long naturezaId, @Param("fonte") Long fonteId,
                           @Param("valor") BigDecimal valor, @Param("comNumero") boolean comNumero,
                           @Param("situacoes") Collection<SituacaoArrecadacao> situacoes);
}
