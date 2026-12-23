package br.gov.sp.defensoria.grp.receita.infra;

import br.gov.sp.defensoria.grp.receita.dominio.SituacaoArrecadacao;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Component;

/** Soma a receita arrecadada (sem estornadas nem excluídas) de um exercício por UG + natureza + fonte. */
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
                        WHERE a.exercicio = :exercicio AND a.situacao IN :validas AND a.dataCredito <= :ate
                          AND (:ug IS NULL OR a.unidadeGestora.id = :ug)
                        GROUP BY a.unidadeGestora.id, a.natureza.id, a.fonte.id
                        """, Linha.class)
                .setParameter("exercicio", exercicio)
                .setParameter("validas", SituacaoArrecadacao.CONTAM_NOS_TOTAIS)
                .setParameter("ate", ate)
                .setParameter("ug", unidadeGestoraId)
                .getResultList();
    }

    /** Arrecadado (sem estornadas nem excluídas) por mês de competência, com filtros opcionais de UG, natureza e fonte. */
    public java.util.Map<Integer, BigDecimal> porMes(short exercicio, Long unidadeGestoraId, Long naturezaId,
                                                     Long fonteId, LocalDate ate) {
        List<Object[]> linhas = em.createQuery("""
                        SELECT a.competencia, SUM(a.valor)
                        FROM Arrecadacao a
                        WHERE a.exercicio = :exercicio AND a.situacao IN :validas AND a.dataCredito <= :ate
                          AND (:ug IS NULL OR a.unidadeGestora.id = :ug)
                          AND (:natureza IS NULL OR a.natureza.id = :natureza)
                          AND (:fonte IS NULL OR a.fonte.id = :fonte)
                        GROUP BY a.competencia
                        """, Object[].class)
                .setParameter("exercicio", exercicio)
                .setParameter("validas", SituacaoArrecadacao.CONTAM_NOS_TOTAIS)
                .setParameter("ate", ate)
                .setParameter("ug", unidadeGestoraId)
                .setParameter("natureza", naturezaId)
                .setParameter("fonte", fonteId)
                .getResultList();
        java.util.Map<Integer, BigDecimal> mapa = new java.util.HashMap<>();
        for (Object[] l : linhas) {
            mapa.put(((Number) l[0]).intValue(), (BigDecimal) l[1]);
        }
        return mapa;
    }
}
