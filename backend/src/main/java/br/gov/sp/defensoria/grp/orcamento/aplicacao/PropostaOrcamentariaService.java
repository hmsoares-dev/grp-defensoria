package br.gov.sp.defensoria.grp.orcamento.aplicacao;

import br.gov.sp.defensoria.grp.comum.EdicaoSimultanea;
import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.UnidadeGestora;
import br.gov.sp.defensoria.grp.comum.UnidadeGestoraRepository;
import br.gov.sp.defensoria.grp.comum.Versao;
import br.gov.sp.defensoria.grp.orcamento.dominio.ClassificacaoDespesa;
import br.gov.sp.defensoria.grp.orcamento.dominio.DotacaoInicial;
import br.gov.sp.defensoria.grp.orcamento.dominio.EtapaProposta;
import br.gov.sp.defensoria.grp.orcamento.dominio.PropostaOrcamentaria;
import br.gov.sp.defensoria.grp.orcamento.infra.ClassificacaoDespesaRepository;
import br.gov.sp.defensoria.grp.orcamento.infra.DotacaoInicialRepository;
import br.gov.sp.defensoria.grp.orcamento.infra.LoaRepository;
import br.gov.sp.defensoria.grp.orcamento.infra.PropostaOrcamentariaRepository;
import br.gov.sp.defensoria.grp.receita.ReceitaParaOrcamento;
import br.gov.sp.defensoria.grp.receita.ReceitaParaOrcamento.Fonte;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * POS (Proposta Orçamentária Setorial) e PLOA (Projeto da LOA) de cada dotação, lado a lado com o valor
 * aprovado na LOA. A LOA considerada é a da lei (dotações iniciais), sem créditos adicionais.
 */
@Service
@Transactional
public class PropostaOrcamentariaService {

    private final PropostaOrcamentariaRepository propostas;
    private final DotacaoInicialRepository dotacoes;
    private final LoaRepository loas;
    private final ClassificacaoDespesaRepository classificacoes;
    private final UnidadeGestoraRepository unidades;
    private final ReceitaParaOrcamento receita;

    public PropostaOrcamentariaService(PropostaOrcamentariaRepository propostas, DotacaoInicialRepository dotacoes,
                                       LoaRepository loas, ClassificacaoDespesaRepository classificacoes,
                                       UnidadeGestoraRepository unidades, ReceitaParaOrcamento receita) {
        this.propostas = propostas;
        this.dotacoes = dotacoes;
        this.loas = loas;
        this.classificacoes = classificacoes;
        this.unidades = unidades;
        this.receita = receita;
    }

    public record Item(Long id, String codigo, String descricao) {
        static Item de(ClassificacaoDespesa c) {
            return new Item(c.getId(), c.getCodigo(), c.getDescricao());
        }

        static Item de(UnidadeGestora u) {
            return new Item(u.getId(), u.getCodigo(), u.getNome());
        }
    }

    /** Uma dotação nas três etapas. Valor nulo = a etapa não tem a dotação (ou ainda não foi informado). */
    public record Linha(Long propostaId, Item unidadeGestora, String programaTrabalho, Item funcao, Item subfuncao,
                       Item programa, Item acao, Item natureza, Item fonte, BigDecimal pos, BigDecimal ploa,
                       BigDecimal loa, Versao versao) {
    }

    public record Comparacao(int exercicio, boolean temLoa, String situacaoLoa, List<Linha> linhas, BigDecimal totalPos,
                             BigDecimal totalPloa, BigDecimal totalLoa) {
    }

    public record Chave(Long unidadeGestoraId, Long funcaoId, Long subfuncaoId, Long programaId, Long acaoId,
                        Long naturezaId, Long fonteId) {
        static Chave de(PropostaOrcamentaria p) {
            return new Chave(p.getUnidadeGestora().getId(), p.getFuncao().getId(), p.getSubfuncao().getId(),
                    p.getPrograma().getId(), p.getAcao().getId(), p.getNatureza().getId(), p.getFonteId());
        }

        static Chave de(DotacaoInicial d) {
            return new Chave(d.getUnidadeGestora().getId(), d.getFuncao().getId(), d.getSubfuncao().getId(),
                    d.getPrograma().getId(), d.getAcao().getId(), d.getNatureza().getId(), d.getFonteId());
        }
    }

    /** Linha em montagem: classificação da POS/PLOA ou da LOA (as duas são iguais quando a chave casa). */
    private static final class Montagem {
        Long propostaId;
        UnidadeGestora ug;
        ClassificacaoDespesa funcao, subfuncao, programa, acao, natureza;
        Long fonteId;
        BigDecimal pos, ploa, loa;
        Versao versao;
    }

    @Transactional(readOnly = true)
    public Comparacao comparacao(int exercicio) {
        Map<Chave, Montagem> mapa = new LinkedHashMap<>();
        for (PropostaOrcamentaria p : propostas.findAllByExercicio((short) exercicio)) {
            Montagem m = mapa.computeIfAbsent(Chave.de(p), k -> new Montagem());
            m.propostaId = p.getId();
            preencher(m, p.getUnidadeGestora(), p.getFuncao(), p.getSubfuncao(), p.getPrograma(), p.getAcao(),
                    p.getNatureza(), p.getFonteId());
            m.pos = p.getValorPos();
            m.ploa = p.getValorPloa();
            m.versao = Versao.de(p);
        }
        var loa = loas.findByExercicio((short) exercicio);
        if (loa.isPresent()) {
            // a lei aprovada: dotações criadas depois por crédito especial não entram
            for (DotacaoInicial d : dotacoes.daLoa(loa.get().getId(), null)) {
                if (d.getAlteracao() != null) continue;
                Montagem m = mapa.computeIfAbsent(Chave.de(d), k -> new Montagem());
                preencher(m, d.getUnidadeGestora(), d.getFuncao(), d.getSubfuncao(), d.getPrograma(), d.getAcao(),
                        d.getNatureza(), d.getFonteId());
                m.loa = m.loa == null ? d.getValor() : m.loa.add(d.getValor());
            }
        }
        Set<Long> idsFontes = new HashSet<>();
        mapa.values().forEach(m -> idsFontes.add(m.fonteId));
        Map<Long, Fonte> fontes = receita.fontes(idsFontes).stream()
                .collect(Collectors.toMap(Fonte::id, Function.identity()));

        List<Linha> linhas = new ArrayList<>();
        for (Montagem m : mapa.values()) {
            Fonte f = fontes.get(m.fonteId);
            linhas.add(new Linha(m.propostaId, Item.de(m.ug),
                    m.funcao.getCodigo() + "." + m.subfuncao.getCodigo() + "." + m.programa.getCodigo() + "."
                            + m.acao.getCodigo(),
                    Item.de(m.funcao), Item.de(m.subfuncao), Item.de(m.programa), Item.de(m.acao), Item.de(m.natureza),
                    f == null ? new Item(m.fonteId, "?", "") : new Item(f.id(), f.codigo(), f.descricao()),
                    m.pos, m.ploa, m.loa, m.versao));
        }
        linhas.sort(Comparator.comparing((Linha l) -> l.unidadeGestora().codigo())
                .thenComparing(Linha::programaTrabalho)
                .thenComparing(l -> l.natureza().codigo())
                .thenComparing(l -> l.fonte().codigo()));
        return new Comparacao(exercicio, loa.isPresent(), loa.map(l -> l.getSituacao().name()).orElse(null), linhas,
                soma(linhas, Linha::pos), soma(linhas, Linha::ploa), soma(linhas, Linha::loa));
    }

    private static void preencher(Montagem m, UnidadeGestora ug, ClassificacaoDespesa funcao,
                                  ClassificacaoDespesa subfuncao, ClassificacaoDespesa programa,
                                  ClassificacaoDespesa acao, ClassificacaoDespesa natureza, Long fonteId) {
        m.ug = ug;
        m.funcao = funcao;
        m.subfuncao = subfuncao;
        m.programa = programa;
        m.acao = acao;
        m.natureza = natureza;
        m.fonteId = fonteId;
    }

    private static BigDecimal soma(List<Linha> linhas, Function<Linha, BigDecimal> valor) {
        return linhas.stream().map(valor).filter(v -> v != null).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * Grava a POS e a PLOA de uma dotação (inclui ou altera). Os dois valores vazios apagam a linha.
     * Devolve a proposta gravada, ou vazio quando apagou.
     */
    public Optional<PropostaOrcamentaria> salvar(int exercicio, Chave c, BigDecimal pos, BigDecimal ploa) {
        if (exercicio < 2000 || exercicio > 2100) {
            throw new RegraNegocioException("Exercício inválido.");
        }
        var existente = propostas
                .findByExercicioAndUnidadeGestoraIdAndFuncaoIdAndSubfuncaoIdAndProgramaIdAndAcaoIdAndNaturezaIdAndFonteId(
                        (short) exercicio, c.unidadeGestoraId(), c.funcaoId(), c.subfuncaoId(), c.programaId(),
                        c.acaoId(), c.naturezaId(), c.fonteId());
        EdicaoSimultanea.conferirExistencia(existente.orElse(null));
        if (pos == null && ploa == null) {
            existente.ifPresent(propostas::delete);
            return Optional.empty();
        }
        if (existente.isPresent()) {
            existente.get().alterarValores(pos, ploa);
            return existente;
        }
        UnidadeGestora ug = unidades.findById(c.unidadeGestoraId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Unidade Gestora não encontrada."));
        if (!ug.disponivelEm(UnidadeGestora.UsoModulo.ORCAMENTO)) {
            throw new RegraNegocioException("Unidade Gestora inativa ou não liberada para o módulo Orçamento.");
        }
        Fonte fonte = receita.fonte(c.fonteId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Fonte de recurso não encontrada."));
        return Optional.of(propostas.save(new PropostaOrcamentaria(exercicio, ug, classificacao(c.funcaoId()),
                classificacao(c.subfuncaoId()), classificacao(c.programaId()), classificacao(c.acaoId()),
                classificacao(c.naturezaId()), fonte.id(), pos, ploa)));
    }

    /** Grava só o valor de uma etapa, mantendo o da outra. Valor vazio apaga o valor dessa etapa. */
    public Optional<PropostaOrcamentaria> salvarEtapa(int exercicio, Chave c, EtapaProposta etapa, BigDecimal valor) {
        var existente = propostas
                .findByExercicioAndUnidadeGestoraIdAndFuncaoIdAndSubfuncaoIdAndProgramaIdAndAcaoIdAndNaturezaIdAndFonteId(
                        (short) exercicio, c.unidadeGestoraId(), c.funcaoId(), c.subfuncaoId(), c.programaId(),
                        c.acaoId(), c.naturezaId(), c.fonteId());
        BigDecimal pos = existente.map(PropostaOrcamentaria::getValorPos).orElse(null);
        BigDecimal ploa = existente.map(PropostaOrcamentaria::getValorPloa).orElse(null);
        if (etapa == EtapaProposta.POS) {
            pos = valor;
        } else {
            ploa = valor;
        }
        return salvar(exercicio, c, pos, ploa);
    }

    private ClassificacaoDespesa classificacao(Long id) {
        return classificacoes.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Classificação da despesa não encontrada."));
    }
}
