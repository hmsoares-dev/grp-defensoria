package br.gov.sp.defensoria.grp.receita.infra;

import br.gov.sp.defensoria.grp.receita.dominio.MovimentoReceita;
import br.gov.sp.defensoria.grp.receita.dominio.SituacaoArrecadacao;
import br.gov.sp.defensoria.grp.receita.dominio.TipoLancamento;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Receita realizada de um exercício: o que entrou menos os estornos, restituições e deduções, cada um na data em que
 * conta. Sem excluídas e sem as transferências do Tesouro, que são somadas à parte.
 */
@Component
public class RealizadoPorClassificacao {

    /** Só um dos quatro valores vem preenchido: as linhas são somadas por quem usa. */
    public record Linha(Long unidadeGestoraId, Long naturezaId, Long fonteId, Valores valores) {
    }

    public record Valores(BigDecimal recebido, BigDecimal estornos, BigDecimal restituicoes, BigDecimal deducoes) {
        public static final Valores ZERO =
                new Valores(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);

        public Valores mais(Valores o) {
            return new Valores(recebido.add(o.recebido), estornos.add(o.estornos),
                    restituicoes.add(o.restituicoes), deducoes.add(o.deducoes));
        }

        /** Entrou de fato: o que foi estornado é erro de lançamento. */
        public BigDecimal bruto() {
            return recebido.subtract(estornos);
        }

        public BigDecimal liquido() {
            return bruto().subtract(restituicoes).subtract(deducoes);
        }

        static Valores de(MovimentoReceita.Tipo tipo, BigDecimal v) {
            BigDecimal z = BigDecimal.ZERO;
            return switch (tipo) {
                case ESTORNO -> new Valores(z, v, z, z);
                case RESTITUICAO -> new Valores(z, z, v, z);
                case DEDUCAO -> new Valores(z, z, z, v);
            };
        }
    }

    private static final String ENTRADAS = """
             FROM Arrecadacao a
            WHERE a.exercicio = :exercicio AND a.dataCredito <= :ate
              AND a.tipo = :tipo AND a.situacao IN :validas
              AND (:ug IS NULL OR a.unidadeGestora.id = :ug)
            """;
    private static final String SAIDAS = """
             FROM MovimentoReceita m JOIN m.arrecadacao a
            WHERE m.exercicio = :exercicio AND m.dataEfeito <= :ate AND m.diminuiReceita
              AND a.tipo = :tipo AND a.situacao IN :validas
              AND (:ug IS NULL OR a.unidadeGestora.id = :ug)
            """;
    private static final String CLASSIFICACAO = """
              AND (:natureza IS NULL OR a.natureza.id = :natureza)
              AND (:fonte IS NULL OR a.fonte.id = :fonte)
            """;

    private final EntityManager em;

    RealizadoPorClassificacao(EntityManager em) {
        this.em = em;
    }

    public List<Linha> somar(short exercicio, Long unidadeGestoraId, LocalDate ate) {
        List<Linha> linhas = new ArrayList<>();
        for (Object[] l : consultar("SELECT a.unidadeGestora.id, a.natureza.id, a.fonte.id, SUM(a.valor)" + ENTRADAS
                + " GROUP BY a.unidadeGestora.id, a.natureza.id, a.fonte.id", exercicio, unidadeGestoraId, ate)) {
            linhas.add(new Linha((Long) l[0], (Long) l[1], (Long) l[2], recebido((BigDecimal) l[3])));
        }
        for (Object[] l : consultar("SELECT a.unidadeGestora.id, a.natureza.id, a.fonte.id, m.tipo, SUM(m.valor)"
                + SAIDAS + " GROUP BY a.unidadeGestora.id, a.natureza.id, a.fonte.id, m.tipo",
                exercicio, unidadeGestoraId, ate)) {
            linhas.add(new Linha((Long) l[0], (Long) l[1], (Long) l[2],
                    Valores.de((MovimentoReceita.Tipo) l[3], (BigDecimal) l[4])));
        }
        return linhas;
    }

    /** Receita líquida por mês de competência, com filtros opcionais de UG, natureza e fonte. */
    public Map<Integer, BigDecimal> porMes(short exercicio, Long unidadeGestoraId, Long naturezaId, Long fonteId,
                                           LocalDate ate) {
        Map<Integer, BigDecimal> mapa = new HashMap<>();
        somarPorMes(mapa, "SELECT a.competencia, SUM(a.valor)" + ENTRADAS + CLASSIFICACAO + " GROUP BY a.competencia",
                exercicio, unidadeGestoraId, naturezaId, fonteId, ate);
        somarPorMes(mapa, "SELECT m.competencia, -SUM(m.valor)" + SAIDAS + CLASSIFICACAO + " GROUP BY m.competencia",
                exercicio, unidadeGestoraId, naturezaId, fonteId, ate);
        return mapa;
    }

    private void somarPorMes(Map<Integer, BigDecimal> mapa, String jpql, short exercicio, Long unidadeGestoraId,
                             Long naturezaId, Long fonteId, LocalDate ate) {
        preparar(jpql, Object[].class, TipoLancamento.RECEITA, exercicio, unidadeGestoraId, ate)
                .setParameter("natureza", naturezaId).setParameter("fonte", fonteId).getResultList()
                .forEach(l -> mapa.merge(((Number) l[0]).intValue(), (BigDecimal) l[1], BigDecimal::add));
    }

    /** Transferências do Tesouro recebidas, menos as estornadas e devolvidas. Não fazem parte da receita. */
    public BigDecimal transferencias(short exercicio, Long unidadeGestoraId, LocalDate ate) {
        return soma("SELECT COALESCE(SUM(a.valor), 0)" + ENTRADAS, exercicio, unidadeGestoraId, ate)
                .subtract(soma("SELECT COALESCE(SUM(m.valor), 0)" + SAIDAS, exercicio, unidadeGestoraId, ate));
    }

    private BigDecimal soma(String jpql, short exercicio, Long unidadeGestoraId, LocalDate ate) {
        return preparar(jpql, BigDecimal.class, TipoLancamento.TRANSFERENCIA_TESOURO, exercicio, unidadeGestoraId, ate)
                .getSingleResult();
    }

    private List<Object[]> consultar(String jpql, short exercicio, Long unidadeGestoraId, LocalDate ate) {
        return preparar(jpql, Object[].class, TipoLancamento.RECEITA, exercicio, unidadeGestoraId, ate).getResultList();
    }

    private <T> TypedQuery<T> preparar(String jpql, Class<T> classe, TipoLancamento tipo, short exercicio,
                                       Long unidadeGestoraId, LocalDate ate) {
        return em.createQuery(jpql, classe)
                .setParameter("exercicio", exercicio).setParameter("ate", ate).setParameter("ug", unidadeGestoraId)
                .setParameter("tipo", tipo).setParameter("validas", SituacaoArrecadacao.CONTAM_NOS_TOTAIS);
    }

    private static Valores recebido(BigDecimal v) {
        return new Valores(v, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
    }
}
