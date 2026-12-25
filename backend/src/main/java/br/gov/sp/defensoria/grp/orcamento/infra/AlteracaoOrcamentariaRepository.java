package br.gov.sp.defensoria.grp.orcamento.infra;

import br.gov.sp.defensoria.grp.orcamento.dominio.AlteracaoOrcamentaria;
import br.gov.sp.defensoria.grp.orcamento.dominio.ItemAlteracao;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AlteracaoOrcamentariaRepository extends JpaRepository<AlteracaoOrcamentaria, Long> {

    @Query("SELECT a FROM AlteracaoOrcamentaria a WHERE a.loa.id = :loa ORDER BY a.numero DESC")
    List<AlteracaoOrcamentaria> daLoa(@Param("loa") Long loaId);

    @Query("SELECT COALESCE(MAX(a.numero), 0) FROM AlteracaoOrcamentaria a WHERE a.loa.id = :loa")
    int ultimoNumero(@Param("loa") Long loaId);

    @Query("SELECT COUNT(i) > 0 FROM ItemAlteracao i WHERE i.fonteId = :fonte")
    boolean existeItemComFonte(@Param("fonte") Long fonteId);

    /** Se a dotação está em alguma alteração, efetivada ou em rascunho. */
    @Query("SELECT COUNT(i) > 0 FROM ItemAlteracao i WHERE i.dotacao.id = :dotacao")
    boolean existeItemNaDotacao(@Param("dotacao") Long dotacaoId);

    /** Soma dos itens efetivados por dotação e operação: [dotacaoId, operacao, soma]. */
    @Query("""
            SELECT i.dotacao.id, i.operacao, SUM(i.valor) FROM ItemAlteracao i
            WHERE i.alteracao.situacao = br.gov.sp.defensoria.grp.orcamento.dominio.SituacaoAlteracao.EFETIVADA
              AND i.dotacao.id IN :ids
            GROUP BY i.dotacao.id, i.operacao
            """)
    List<Object[]> movimentadoPorDotacao(@Param("ids") Collection<Long> dotacaoIds);

    /** Itens efetivados de uma dotação (histórico de créditos e remanejamentos). */
    @Query("""
            SELECT i FROM ItemAlteracao i JOIN FETCH i.alteracao a
            WHERE a.situacao = br.gov.sp.defensoria.grp.orcamento.dominio.SituacaoAlteracao.EFETIVADA
              AND i.dotacao.id = :dotacao
            ORDER BY a.efetivadaEm
            """)
    List<ItemAlteracao> movimentosDaDotacao(@Param("dotacao") Long dotacaoId);
}
