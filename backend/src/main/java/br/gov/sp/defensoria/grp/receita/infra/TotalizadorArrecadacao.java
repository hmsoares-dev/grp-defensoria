package br.gov.sp.defensoria.grp.receita.infra;

import br.gov.sp.defensoria.grp.receita.dominio.Arrecadacao;
import br.gov.sp.defensoria.grp.receita.dominio.MovimentoReceita;
import br.gov.sp.defensoria.grp.receita.dominio.SituacaoArrecadacao;
import br.gov.sp.defensoria.grp.receita.dominio.TipoLancamento;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;

/** Soma, no banco, os valores de um filtro, sem contar os lançamentos excluídos. */
@Component
public class TotalizadorArrecadacao {

    private final EntityManager em;

    TotalizadorArrecadacao(EntityManager em) {
        this.em = em;
    }

    /** Valor recebido, antes de estornos, restituições e deduções. */
    public BigDecimal recebido(Specification<Arrecadacao> filtro, TipoLancamento tipo) {
        var cb = em.getCriteriaBuilder();
        var q = cb.createQuery(BigDecimal.class);
        var raiz = q.from(Arrecadacao.class);
        q.select(cb.coalesce(cb.sum(raiz.<BigDecimal>get("valor")), BigDecimal.ZERO))
                .where(filtro.toPredicate(raiz, q, cb), cb.equal(raiz.get("tipo"), tipo),
                        raiz.get("situacao").in(SituacaoArrecadacao.CONTAM_NOS_TOTAIS));
        return em.createQuery(q).getSingleResult();
    }

    /** Estornos, restituições e deduções feitos no período do filtro, mesmo que a receita seja de outro mês. */
    public BigDecimal devolvido(Specification<MovimentoReceita> filtro, TipoLancamento tipo) {
        var cb = em.getCriteriaBuilder();
        var q = cb.createQuery(BigDecimal.class);
        var raiz = q.from(MovimentoReceita.class);
        var receita = raiz.get("arrecadacao");
        q.select(cb.coalesce(cb.sum(raiz.<BigDecimal>get("valor")), BigDecimal.ZERO))
                .where(filtro.toPredicate(raiz, q, cb), cb.equal(receita.get("tipo"), tipo),
                        cb.isTrue(raiz.get("diminuiReceita")),
                        receita.get("situacao").in(SituacaoArrecadacao.CONTAM_NOS_TOTAIS));
        return em.createQuery(q).getSingleResult();
    }
}
