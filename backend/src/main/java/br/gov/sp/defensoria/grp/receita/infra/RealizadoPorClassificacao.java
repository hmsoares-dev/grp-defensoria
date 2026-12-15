package br.gov.sp.defensoria.grp.receita.infra;

import br.gov.sp.defensoria.grp.receita.dominio.SituacaoArrecadacao;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Component;

/** Soma a receita arrecadada (sem estornos) de um exercício por UG + natureza + fonte. */
@Component
public class RealizadoPorClassificacao {

    public record Linha(Long unidadeGestoraId, Long naturezaId, Long fonteId, BigDecimal valor) {
    }

    private final EntityManager em;

    RealizadoPorClassificacao(EntityManager em) {
        this.em = em;
    }

    public List<Linha> somar(short exercicio, Long unidadeGestoraId, LocalDate ate) {
        return em.createQuery("""
                        SELECT new br.gov.sp.defensoria.grp.receita.infra.RealizadoPorClassificacao$Linha(
                               a.unidadeGestora.id, a.natureza.id, a.fonte.id, SUM(a.valor))
                        FROM Arrecadacao a
                        WHERE a.exercicio = :exercicio AND a.situacao <> :estornada AND a.dataCredito <= :ate
                          AND (:ug IS NULL OR a.unidadeGestora.id = :ug)
                        GROUP BY a.unidadeGestora.id, a.natureza.id, a.fonte.id
                        """, Linha.class)
                .setParameter("exercicio", exercicio)
                .setParameter("estornada", SituacaoArrecadacao.ESTORNADA)
                .setParameter("ate", ate)
                .setParameter("ug", unidadeGestoraId)
                .getResultList();
    }
}
