package br.gov.sp.defensoria.grp.orcamento.aplicacao;

import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.orcamento.ExecucaoDaDespesa;
import br.gov.sp.defensoria.grp.orcamento.ExecucaoDaDespesa.EmpenhoDaDotacao;
import br.gov.sp.defensoria.grp.orcamento.ExecucaoDaDespesa.Totais;
import br.gov.sp.defensoria.grp.orcamento.dominio.DotacaoInicial;
import br.gov.sp.defensoria.grp.orcamento.dominio.ItemAlteracao;
import br.gov.sp.defensoria.grp.orcamento.dominio.Loa;
import br.gov.sp.defensoria.grp.orcamento.dominio.OperacaoAlteracao;
import br.gov.sp.defensoria.grp.orcamento.infra.AlteracaoOrcamentariaRepository;
import br.gov.sp.defensoria.grp.orcamento.infra.DotacaoInicialRepository;
import br.gov.sp.defensoria.grp.orcamento.infra.LoaRepository;
import br.gov.sp.defensoria.grp.receita.ReceitaParaOrcamento;
import br.gov.sp.defensoria.grp.receita.ReceitaParaOrcamento.Fonte;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Saldo das dotações: valor inicial da LOA + créditos/remanejamentos efetivados = dotação atualizada;
 * menos o empenhado (Contratos, ARP e Despesa sem contrato) = saldo disponível.
 */
@Service
@Transactional(readOnly = true)
public class SaldoDotacoesService {

    private final LoaRepository loas;
    private final DotacaoInicialRepository dotacoes;
    private final AlteracaoOrcamentariaRepository alteracoes;
    private final ExecucaoDaDespesa execucao;
    private final ReceitaParaOrcamento receita;

    public SaldoDotacoesService(LoaRepository loas, DotacaoInicialRepository dotacoes,
                                AlteracaoOrcamentariaRepository alteracoes, ExecucaoDaDespesa execucao,
                                ReceitaParaOrcamento receita) {
        this.loas = loas;
        this.dotacoes = dotacoes;
        this.alteracoes = alteracoes;
        this.execucao = execucao;
        this.receita = receita;
    }

    /** Valores de uma dotação. atualizada = inicial + suplementado − reduzido; disponível = atualizada − empenhado. */
    public record Valores(BigDecimal inicial, BigDecimal suplementado, BigDecimal reduzido, BigDecimal atualizada,
                          BigDecimal empenhado, BigDecimal liquidado, BigDecimal pago, BigDecimal disponivel) {
    }

    public record SaldoDotacao(DotacaoInicial dotacao, Fonte fonte, Valores valores) {
    }

    public record Detalhe(SaldoDotacao saldo, List<ItemAlteracao> movimentos, List<EmpenhoDaDotacao> empenhos) {
    }

    public List<SaldoDotacao> saldos(int exercicio, Long unidadeGestoraId, Long naturezaId, Long fonteId) {
        Loa loa = loas.findByExercicio((short) exercicio)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Não há LOA cadastrada para " + exercicio + "."));
        List<DotacaoInicial> lista = dotacoes.daLoa(loa.getId(), unidadeGestoraId).stream()
                .filter(d -> naturezaId == null || d.getNatureza().getId().equals(naturezaId))
                .filter(d -> fonteId == null || d.getFonteId().equals(fonteId))
                .toList();
        return montar(lista);
    }

    public Detalhe detalhe(Long dotacaoId) {
        DotacaoInicial d = dotacoes.findById(dotacaoId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Dotação não encontrada."));
        return new Detalhe(montar(List.of(d)).getFirst(), alteracoes.movimentosDaDotacao(dotacaoId),
                execucao.empenhosDaDotacao(dotacaoId));
    }

    /** Valores (sem a fonte) das dotações pedidas. */
    public Map<Long, Valores> valores(Collection<DotacaoInicial> lista) {
        if (lista.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = lista.stream().map(DotacaoInicial::getId).toList();
        Map<Long, BigDecimal> suplementado = new HashMap<>();
        Map<Long, BigDecimal> reduzido = new HashMap<>();
        for (Object[] l : alteracoes.movimentadoPorDotacao(ids)) {
            (l[1] == OperacaoAlteracao.ACRESCIMO ? suplementado : reduzido).put((Long) l[0], (BigDecimal) l[2]);
        }
        Map<Long, Totais> totais = execucao.totaisPorDotacao(ids);
        Map<Long, Valores> resultado = new HashMap<>();
        for (DotacaoInicial d : lista) {
            BigDecimal sup = suplementado.getOrDefault(d.getId(), BigDecimal.ZERO);
            BigDecimal red = reduzido.getOrDefault(d.getId(), BigDecimal.ZERO);
            BigDecimal atualizada = d.getValor().add(sup).subtract(red);
            Totais t = totais.getOrDefault(d.getId(), Totais.ZERO);
            resultado.put(d.getId(), new Valores(d.getValor(), sup, red, atualizada, t.empenhado(), t.liquidado(),
                    t.pago(), atualizada.subtract(t.empenhado())));
        }
        return resultado;
    }

    /** Dotação atualizada (inicial + créditos − reduções efetivados), sem olhar a execução. */
    public Map<Long, BigDecimal> atualizadas(Collection<DotacaoInicial> lista) {
        Map<Long, BigDecimal> resultado = new HashMap<>();
        lista.forEach(d -> resultado.put(d.getId(), d.getValor()));
        if (!lista.isEmpty()) {
            for (Object[] l : alteracoes.movimentadoPorDotacao(resultado.keySet())) {
                BigDecimal v = (BigDecimal) l[2];
                resultado.merge((Long) l[0], l[1] == OperacaoAlteracao.ACRESCIMO ? v : v.negate(), BigDecimal::add);
            }
        }
        return resultado;
    }

    private List<SaldoDotacao> montar(List<DotacaoInicial> lista) {
        Map<Long, Valores> valores = valores(lista);
        Map<Long, Fonte> fontes = receita.fontes(lista.stream().map(DotacaoInicial::getFonteId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Fonte::id, Function.identity()));
        return lista.stream().map(d -> new SaldoDotacao(d, fontes.get(d.getFonteId()), valores.get(d.getId()))).toList();
    }
}
