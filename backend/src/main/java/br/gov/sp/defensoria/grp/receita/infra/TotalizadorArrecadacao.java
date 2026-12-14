package br.gov.sp.defensoria.grp.receita.infra;

import br.gov.sp.defensoria.grp.receita.dominio.Arrecadacao;
import br.gov.sp.defensoria.grp.receita.dominio.SituacaoArrecadacao;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;

/** Soma, no banco, o valor das receitas de um filtro, sem contar as estornadas nem as excluídas. */
@Component
public class TotalizadorArrecadacao {

    private final EntityManager em;

    TotalizadorArrecadacao(EntityManager em) {
        this.em = em;
    }

    public BigDecimal somar(Specification<Arrecadacao> filtro) {
        var cb = em.getCriteriaBuilder();
        var q = cb.createQuery(BigDecimal.class);
        var raiz = q.from(Arrecadacao.class);
        var condicao = filtro.toPredicate(raiz, q, cb);
        var naoEstornada = cb.not(raiz.get("situacao").in(SituacaoArrecadacao.ESTORNADA, SituacaoArrecadacao.EXCLUIDA));
        q.select(cb.coalesce(cb.sum(raiz.<BigDecimal>get("valor")), BigDecimal.ZERO))
                .where(condicao == null ? naoEstornada : cb.and(condicao, naoEstornada));
        return em.createQuery(q).getSingleResult();
    }
}
