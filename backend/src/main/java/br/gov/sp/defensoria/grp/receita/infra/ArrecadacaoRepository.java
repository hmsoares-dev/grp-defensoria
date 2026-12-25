package br.gov.sp.defensoria.grp.receita.infra;

import br.gov.sp.defensoria.grp.receita.dominio.Arrecadacao;
import br.gov.sp.defensoria.grp.receita.dominio.SituacaoArrecadacao;
import br.gov.sp.defensoria.grp.receita.dominio.TipoDocumento;
import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ArrecadacaoRepository extends JpaRepository<Arrecadacao, Long>, JpaSpecificationExecutor<Arrecadacao> {

    /** Segura a receita até o fim da transação: dois estornos ao mesmo tempo não passam do valor dela. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Arrecadacao a WHERE a.id = :id")
    Optional<Arrecadacao> buscarParaAlterar(@Param("id") Long id);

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
            WHERE a.unidadeGestora.id = :ug AND a.dataCredito = :data
              AND (a.natureza.id = :natureza OR (:natureza IS NULL AND a.natureza IS NULL))
              AND a.fonte.id = :fonte AND a.valor = :valor AND a.situacao IN :situacoes
              AND (:comNumero = FALSE OR a.numeroDocumento IS NULL)
            """)
    boolean existeParecida(@Param("ug") Long unidadeGestoraId, @Param("data") LocalDate dataCredito,
                           @Param("natureza") Long naturezaId, @Param("fonte") Long fonteId,
                           @Param("valor") BigDecimal valor, @Param("comNumero") boolean comNumero,
                           @Param("situacoes") Collection<SituacaoArrecadacao> situacoes);
}
