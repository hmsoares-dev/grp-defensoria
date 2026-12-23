package br.gov.sp.defensoria.grp.orcamento.aplicacao;

import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.UnidadeGestora;
import br.gov.sp.defensoria.grp.comum.UnidadeGestoraRepository;
import br.gov.sp.defensoria.grp.orcamento.dominio.ClassificacaoDespesa;
import br.gov.sp.defensoria.grp.orcamento.dominio.DotacaoInicial;
import br.gov.sp.defensoria.grp.orcamento.dominio.Loa;
import br.gov.sp.defensoria.grp.orcamento.dominio.TipoClassificacaoDespesa;
import br.gov.sp.defensoria.grp.orcamento.infra.ClassificacaoDespesaRepository;
import br.gov.sp.defensoria.grp.orcamento.infra.DotacaoInicialRepository;
import br.gov.sp.defensoria.grp.orcamento.infra.LoaRepository;
import br.gov.sp.defensoria.grp.receita.ReceitaParaOrcamento;
import br.gov.sp.defensoria.grp.receita.ReceitaParaOrcamento.Fonte;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.AuditorAware;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Cadastro da LOA: dados da lei, despesa fixada (dotações), classificações da despesa e resumo com a receita. */
@Service
@Transactional
public class OrcamentoService {

    private final LoaRepository loas;
    private final DotacaoInicialRepository dotacoes;
    private final ClassificacaoDespesaRepository classificacoes;
    private final UnidadeGestoraRepository unidades;
    private final ReceitaParaOrcamento receita;
    private final AuditorAware<String> auditor;
    private final Clock relogio = Clock.systemDefaultZone();

    public OrcamentoService(LoaRepository loas, DotacaoInicialRepository dotacoes,
                            ClassificacaoDespesaRepository classificacoes, UnidadeGestoraRepository unidades,
                            ReceitaParaOrcamento receita, AuditorAware<String> auditor) {
        this.loas = loas;
        this.dotacoes = dotacoes;
        this.classificacoes = classificacoes;
        this.unidades = unidades;
        this.receita = receita;
        this.auditor = auditor;
    }

    // ---------- Classificações da despesa ----------

    @Transactional(readOnly = true)
    public List<ClassificacaoDespesa> classificacoes(TipoClassificacaoDespesa tipo) {
        return classificacoes.findAllByTipoOrderByCodigoAsc(tipo);
    }

    public ClassificacaoDespesa incluirClassificacao(TipoClassificacaoDespesa tipo, String codigo, String descricao) {
        String cod = codigo.trim();
        if (!tipo.codigoValido(cod)) {
            throw new RegraNegocioException("Código de " + tipo.nome() + " inválido. Use o formato " + tipo.exemplo() + ".");
        }
        if (classificacoes.existsByTipoAndCodigo(tipo, cod)) {
            throw new RegraNegocioException("Já existe " + tipo.nome() + " com o código " + cod + ".");
        }
        return classificacoes.save(new ClassificacaoDespesa(tipo, cod, descricao.trim()));
    }

    // ---------- LOA ----------

    public record DadosLei(String numeroLei, LocalDate dataLei, LocalDate dataPublicacao, String observacao) {
    }

    @Transactional(readOnly = true)
    public List<Loa> loas() {
        return loas.findAllByOrderByExercicioDesc();
    }

    @Transactional(readOnly = true)
    public Loa loa(int exercicio) {
        return loas.findByExercicio((short) exercicio)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Não há LOA cadastrada para " + exercicio + "."));
    }

    @Transactional(readOnly = true)
    public BigDecimal totalDespesa(Loa loa) {
        return dotacoes.totalDaLoa(loa.getId());
    }

    @Transactional(readOnly = true)
    public long quantidadeDotacoes(Loa loa) {
        return dotacoes.countByLoaIdAndAlteracaoIsNull(loa.getId());
    }

    public Loa criarLoa(int exercicio, DadosLei d) {
        if (loas.existsByExercicio((short) exercicio)) {
            throw new RegraNegocioException("Já existe LOA cadastrada para " + exercicio + ".");
        }
        return loas.save(new Loa(exercicio, d.numeroLei(), d.dataLei(), d.dataPublicacao(), d.observacao()));
    }

    public Loa alterarLoa(int exercicio, DadosLei d) {
        Loa loa = loa(exercicio);
        loa.alterarDados(d.numeroLei(), d.dataLei(), d.dataPublicacao(), d.observacao());
        return loa;
    }

    public Loa publicar(int exercicio) {
        receita.travarPrevisoes(exercicio);
        Loa loa = loa(exercicio);
        loa.publicar(dotacoes.countByLoaIdAndAlteracaoIsNull(loa.getId()), auditor.getCurrentAuditor().orElse("sistema"),
                Instant.now(relogio));
        return loa;
    }

    // ---------- Despesa fixada ----------

    public record NovaDotacao(Long unidadeGestoraId, Long funcaoId, Long subfuncaoId, Long programaId, Long acaoId,
                              Long naturezaId, Long fonteId, BigDecimal valor) {
    }

    /** Dotação com a fonte já resolvida (a fonte é do módulo de Receita). */
    public record DotacaoComFonte(DotacaoInicial dotacao, Fonte fonte) {
    }

    @Transactional(readOnly = true)
    public List<DotacaoComFonte> dotacoes(int exercicio, Long unidadeGestoraId) {
        Loa loa = loa(exercicio);
        // as dotações criadas por crédito especial não são da lei: aparecem no saldo das dotações
        List<DotacaoInicial> lista = dotacoes.daLoa(loa.getId(), unidadeGestoraId).stream()
                .filter(d -> d.getAlteracao() == null).toList();
        Map<Long, Fonte> fontes = fontesPorId(lista.stream().map(DotacaoInicial::getFonteId).collect(Collectors.toSet()));
        return lista.stream().map(d -> new DotacaoComFonte(d, fontes.get(d.getFonteId()))).toList();
    }

    public DotacaoComFonte incluirDotacao(int exercicio, NovaDotacao n) {
        Loa loa = loa(exercicio);
        loa.exigirEmElaboracao();
        UnidadeGestora ug = unidades.findById(n.unidadeGestoraId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Unidade Gestora não encontrada."));
        if (!ug.disponivelEm(UnidadeGestora.UsoModulo.ORCAMENTO)) {
            throw new RegraNegocioException("Unidade Gestora inativa ou não liberada para o módulo Orçamento.");
        }
        Fonte fonte = receita.fonte(n.fonteId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Fonte de recurso não encontrada."));
        if (dotacoes.existsByLoaIdAndUnidadeGestoraIdAndFuncaoIdAndSubfuncaoIdAndProgramaIdAndAcaoIdAndNaturezaIdAndFonteId(
                loa.getId(), n.unidadeGestoraId(), n.funcaoId(), n.subfuncaoId(), n.programaId(), n.acaoId(),
                n.naturezaId(), n.fonteId())) {
            throw new RegraNegocioException("Já existe dotação com essa UG, programa de trabalho, natureza e fonte. "
                    + "Altere o valor da que já existe.");
        }
        var d = new DotacaoInicial(loa, ug, classificacao(n.funcaoId()), classificacao(n.subfuncaoId()),
                classificacao(n.programaId()), classificacao(n.acaoId()), classificacao(n.naturezaId()),
                fonte.id(), n.valor());
        return new DotacaoComFonte(dotacoes.save(d), fonte);
    }

    public DotacaoComFonte alterarValor(Long dotacaoId, BigDecimal valor) {
        DotacaoInicial d = dotacao(dotacaoId);
        d.alterarValor(valor);
        return new DotacaoComFonte(d, receita.fonte(d.getFonteId()).orElse(null));
    }

    public void excluirDotacao(Long dotacaoId) {
        DotacaoInicial d = dotacao(dotacaoId);
        d.getLoa().exigirEmElaboracao();
        dotacoes.delete(d);
    }

    private DotacaoInicial dotacao(Long id) {
        return dotacoes.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Dotação não encontrada."));
    }

    private ClassificacaoDespesa classificacao(Long id) {
        return classificacoes.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Classificação da despesa não encontrada."));
    }

    private Map<Long, Fonte> fontesPorId(Set<Long> ids) {
        return receita.fontes(ids).stream().collect(Collectors.toMap(Fonte::id, Function.identity()));
    }

    // ---------- Resumo: receita estimada x despesa fixada ----------

    public record LinhaResumo(String codigo, String descricao, BigDecimal receitaEstimada, BigDecimal despesaFixada,
                              BigDecimal diferenca) {
    }

    public record Resumo(int exercicio, BigDecimal receitaEstimada, BigDecimal despesaFixada, BigDecimal diferenca,
                         List<LinhaResumo> porUnidade, List<LinhaResumo> porFonte,
                         List<ReceitaParaOrcamento.ReceitaEstimada> receitas) {
    }

    @Transactional(readOnly = true)
    public Resumo resumo(int exercicio) {
        Loa loa = loa(exercicio);
        List<ReceitaParaOrcamento.ReceitaEstimada> receitas = receita.receitaEstimadaNaLoa(exercicio);
        List<DotacaoInicial> despesas = dotacoes.daLoa(loa.getId(), null);

        Map<String, Acumulado> porUg = new TreeMap<>();
        Map<String, Acumulado> porFonte = new TreeMap<>();
        for (var r : receitas) {
            porUg.computeIfAbsent(r.unidadeGestora().codigo(), k -> new Acumulado(r.unidadeGestora().nome()))
                    .receita(r.valor());
            porFonte.computeIfAbsent(r.fonte().codigo(), k -> new Acumulado(r.fonte().descricao())).receita(r.valor());
        }
        Set<Long> idsFontes = new HashSet<>();
        despesas.forEach(d -> idsFontes.add(d.getFonteId()));
        Map<Long, Fonte> fontes = fontesPorId(idsFontes);
        for (var d : despesas) {
            var ug = d.getUnidadeGestora();
            porUg.computeIfAbsent(ug.getCodigo(), k -> new Acumulado(ug.getNome())).despesa(d.getValor());
            Fonte f = fontes.get(d.getFonteId());
            porFonte.computeIfAbsent(f.codigo(), k -> new Acumulado(f.descricao())).despesa(d.getValor());
        }
        BigDecimal totalReceita = receitas.stream().map(ReceitaParaOrcamento.ReceitaEstimada::valor)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalDespesa = despesas.stream().map(DotacaoInicial::getValor).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<ReceitaParaOrcamento.ReceitaEstimada> receitasOrdenadas = new ArrayList<>(receitas);
        receitasOrdenadas.sort(Comparator.comparing((ReceitaParaOrcamento.ReceitaEstimada r) -> r.unidadeGestora().codigo())
                .thenComparing(ReceitaParaOrcamento.ReceitaEstimada::naturezaCodigo)
                .thenComparing(r -> r.fonte().codigo()));
        return new Resumo(exercicio, totalReceita, totalDespesa, totalReceita.subtract(totalDespesa),
                linhas(porUg), linhas(porFonte), receitasOrdenadas);
    }

    private static List<LinhaResumo> linhas(Map<String, Acumulado> mapa) {
        Map<String, Acumulado> ordenado = new LinkedHashMap<>(mapa);
        return ordenado.entrySet().stream()
                .map(e -> new LinhaResumo(e.getKey(), e.getValue().descricao, e.getValue().receita,
                        e.getValue().despesa, e.getValue().receita.subtract(e.getValue().despesa)))
                .toList();
    }

    private static final class Acumulado {
        final String descricao;
        BigDecimal receita = BigDecimal.ZERO;
        BigDecimal despesa = BigDecimal.ZERO;

        Acumulado(String descricao) {
            this.descricao = descricao;
        }

        void receita(BigDecimal v) { receita = receita.add(v); }
        void despesa(BigDecimal v) { despesa = despesa.add(v); }
    }
}
