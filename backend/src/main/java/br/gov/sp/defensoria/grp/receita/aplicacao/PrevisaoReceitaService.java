package br.gov.sp.defensoria.grp.receita.aplicacao;

import br.gov.sp.defensoria.grp.comum.Liberacao;
import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.Trava;
import br.gov.sp.defensoria.grp.comum.UnidadeGestora;
import br.gov.sp.defensoria.grp.comum.UnidadeGestoraRepository;
import br.gov.sp.defensoria.grp.comum.acesso.Area;
import br.gov.sp.defensoria.grp.receita.LoaPublicada;
import br.gov.sp.defensoria.grp.receita.dominio.FonteRecurso;
import br.gov.sp.defensoria.grp.receita.dominio.MesReceita;
import br.gov.sp.defensoria.grp.receita.dominio.NaturezaReceita;
import br.gov.sp.defensoria.grp.receita.dominio.PrevisaoReceita;
import br.gov.sp.defensoria.grp.receita.dominio.RevisaoPrevisao;
import br.gov.sp.defensoria.grp.receita.dominio.ValoresMensais;
import br.gov.sp.defensoria.grp.receita.infra.FonteRecursoRepository;
import br.gov.sp.defensoria.grp.receita.infra.MesReceitaRepository;
import br.gov.sp.defensoria.grp.receita.infra.NaturezaFonteRepository;
import br.gov.sp.defensoria.grp.receita.infra.NaturezaReceitaRepository;
import br.gov.sp.defensoria.grp.receita.infra.PrevisaoReceitaRepository;
import br.gov.sp.defensoria.grp.receita.infra.RealizadoPorClassificacao;
import br.gov.sp.defensoria.grp.receita.infra.RealizadoPorClassificacao.Valores;
import br.gov.sp.defensoria.grp.receita.infra.TravaReceita;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Casos de uso da receita prevista (LOA + revisões) e do comparativo previsto x realizado. */
@Service
@Transactional
public class PrevisaoReceitaService {

    private final PrevisaoReceitaRepository previsoes;
    private final UnidadeGestoraRepository unidades;
    private final NaturezaReceitaRepository naturezas;
    private final FonteRecursoRepository fontes;
    private final NaturezaFonteRepository combinacoes;
    private final RealizadoPorClassificacao realizado;
    private final MesReceitaRepository meses;
    private final TravaReceita trava;
    private final LoaPublicada loa;
    private final Clock relogio;

    public PrevisaoReceitaService(PrevisaoReceitaRepository previsoes, UnidadeGestoraRepository unidades,
                                  NaturezaReceitaRepository naturezas, FonteRecursoRepository fontes,
                                  NaturezaFonteRepository combinacoes, RealizadoPorClassificacao realizado,
                                  MesReceitaRepository meses, TravaReceita trava, LoaPublicada loa) {
        this.previsoes = previsoes;
        this.unidades = unidades;
        this.naturezas = naturezas;
        this.fontes = fontes;
        this.combinacoes = combinacoes;
        this.realizado = realizado;
        this.meses = meses;
        this.trava = trava;
        this.loa = loa;
        this.relogio = Clock.systemDefaultZone();
    }

    public record NovaPrevisao(Long unidadeGestoraId, Integer exercicio, Long naturezaId, Long fonteId,
                               List<BigDecimal> valoresMensais, String atoLoa) {
    }

    public record NovaRevisao(LocalDate dataRevisao, List<BigDecimal> valoresMensais, String ato,
                              String justificativa) {
    }

    public PrevisaoReceita incluir(NovaPrevisao n) {
        UnidadeGestora ug = unidades.findById(n.unidadeGestoraId())
                .filter(u -> u.disponivelEm(UnidadeGestora.UsoModulo.RECEITA))
                .orElseThrow(() -> new RegraNegocioException(
                        "Unidade Gestora inexistente, inativa ou não liberada para o módulo Receita."));
        NaturezaReceita natureza = naturezas.findById(n.naturezaId())
                .orElseThrow(() -> new RegraNegocioException("Natureza de receita inexistente."));
        FonteRecurso fonte = fontes.findById(n.fonteId())
                .filter(FonteRecurso::isAtiva)
                .orElseThrow(() -> new RegraNegocioException("Fonte de recurso inexistente ou inativa."));
        int ano = n.exercicio();

        if (!natureza.isAnalitica()) {
            throw new RegraNegocioException("A natureza " + natureza.getCodigo() + " é sintética e não recebe previsão.");
        }
        LocalDate inicioAno = LocalDate.of(ano, 1, 1);
        LocalDate fimAno = LocalDate.of(ano, 12, 31);
        boolean vigenteNoAno = !natureza.getVigenciaInicio().isAfter(fimAno)
                && (natureza.getVigenciaFim() == null || !natureza.getVigenciaFim().isBefore(inicioAno));
        if (!vigenteNoAno) {
            throw new RegraNegocioException("A natureza " + natureza.getCodigo() + " não está vigente em " + ano + ".");
        }
        if (combinacoes.contarCombinacoes(ug.getId(), ano) > 0
                && !combinacoes.combinacaoValida(ug.getId(), ano, natureza.getId(), fonte.getId())) {
            throw new RegraNegocioException("A combinação da natureza " + natureza.getCodigo() + " com a fonte "
                    + fonte.getCodigo() + " não é válida para esta UG em " + ano + ".");
        }
        if (previsoes.existsByUnidadeGestoraIdAndExercicioAndNaturezaIdAndFonteId(
                ug.getId(), (short) ano, natureza.getId(), fonte.getId())) {
            throw new RegraNegocioException("Já existe previsão de " + ano + " para esta UG, natureza e fonte. "
                    + "Para mudar o valor, registre uma revisão.");
        }
        ValoresMensais valores = new ValoresMensais(n.valoresMensais());
        trava.paraGravar(ano);
        // Publicada a lei, a receita estimada nela não muda. Valor zero é aceito: abre caminho para as revisões
        if (valores.total().signum() != 0 && loa.publicada(ano)) {
            Liberacao.exigir(Trava.LOA_PUBLICADA, Area.RECEITA, "A LOA de " + ano + " já foi publicada e o valor inicial "
                    + "não pode mais ser incluído. Cadastre com zero em todos os meses e registre o valor em uma revisão.",
                    "A LOA de " + ano + " já foi publicada. O valor entra como receita estimada na lei.");
        }
        String ato = n.atoLoa() == null || n.atoLoa().isBlank() ? null : n.atoLoa().trim();
        return previsoes.save(new PrevisaoReceita(ug, ano, natureza, fonte, valores,
                ato, meses.mesesFechados(ano)));
    }

    public RevisaoPrevisao revisar(Long previsaoId, NovaRevisao r) {
        PrevisaoReceita p = previsoes.buscarParaRevisar(previsaoId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Previsão " + previsaoId + " não encontrada."));
        String ato = r.ato() == null || r.ato().isBlank() ? null : r.ato().trim();
        trava.paraGravar(p.getExercicio());
        RevisaoPrevisao revisao = p.revisar(r.dataRevisao(), new ValoresMensais(r.valoresMensais()), ato,
                r.justificativa(), LocalDate.now(relogio), meses.mesesFechados(p.getExercicio()));
        previsoes.flush();
        return revisao;
    }

    /** Exclui a previsão com todas as revisões: só o Administrador Geral. Os dados ficam na trilha de auditoria. */
    public void excluir(Long id) {
        PrevisaoReceita p = buscar(id);
        int ano = p.getExercicio();
        trava.paraGravar(ano);
        ValoresMensais atuais = p.getMesesAtuais();
        ValoresMensais iniciais = p.getMesesIniciais();
        boolean mesFechado = meses.mesesFechados(ano).stream()
                .anyMatch(m -> atuais.mes(m).signum() != 0 || iniciais.mes(m).signum() != 0);
        int revisoes = p.getRevisoes().size();
        Liberacao.exigir(Trava.EXCLUSAO_PREVISAO, Trava.EXCLUSAO_PREVISAO.area(),
                "Previsão de receita não pode ser excluída. Para mudar o valor, registre uma revisão.",
                "A previsão de " + ano + " da natureza " + p.getNatureza().getCodigo() + ", fonte " + p.getFonte().getCodigo()
                        + ", será excluída" + (revisoes == 0 ? "" : revisoes == 1 ? " com a revisão dela" : " com as " + revisoes + " revisões dela")
                        + " e sai do Previsto x realizado."
                        + (loa.publicada(ano) ? " A LOA de " + ano + " já foi publicada." : "")
                        + (mesFechado ? " Há valor em mês fechado, que também sai." : ""));
        previsoes.delete(p);
    }

    @Transactional(readOnly = true)
    public PrevisaoReceita buscar(Long id) {
        return previsoes.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Previsão " + id + " não encontrada."));
    }

    @Transactional(readOnly = true)
    public List<PrevisaoReceita> doExercicio(int exercicio, Long unidadeGestoraId) {
        return previsoes.doExercicio((short) exercicio, unidadeGestoraId);
    }

    /** Uma linha do comparativo: UG + natureza + fonte. */
    public record LinhaComparativo(UnidadeGestora unidadeGestora, NaturezaReceita natureza, FonteRecurso fonte,
                                   BigDecimal previstoInicial, BigDecimal previstoAtualizado, BigDecimal realizado,
                                   BigDecimal diferenca, BigDecimal percentualRealizado) {
    }

    /**
     * totalRealizado = totalBruto (já sem os estornos) - totalRestituicoes - totalDeducoes. As transferências do
     * Tesouro não são receita e ficam fora de tudo isso.
     */
    public record Comparativo(int exercicio, LocalDate ate, List<LinhaComparativo> linhas,
                              BigDecimal totalPrevistoInicial, BigDecimal totalPrevistoAtualizado,
                              BigDecimal totalRealizado, BigDecimal totalDiferenca, BigDecimal percentualRealizado,
                              BigDecimal totalBruto, BigDecimal totalRestituicoes, BigDecimal totalDeducoes,
                              BigDecimal totalTransferencias) {
    }

    /**
     * Previsto x realizado do exercício, na posição de uma data (padrão: hoje, ou 31/12 para anos passados).
     * A previsão atualizada considera só as revisões feitas até essa data; o realizado, só os créditos,
     * estornos, restituições e deduções até ela.
     */
    @Transactional(readOnly = true)
    public Comparativo comparativo(int exercicio, Long unidadeGestoraId, LocalDate ate) {
        LocalDate fimAno = LocalDate.of(exercicio, 12, 31);
        LocalDate hoje = LocalDate.now(relogio);
        LocalDate posicao = ate != null ? ate : (hoje.isBefore(fimAno) ? hoje : fimAno);

        record Chave(Long ug, Long natureza, Long fonte) {
        }
        Map<Chave, PrevisaoReceita> previstas = new LinkedHashMap<>();
        for (PrevisaoReceita p : previsoes.doExercicio((short) exercicio, unidadeGestoraId)) {
            previstas.put(new Chave(p.getUnidadeGestora().getId(), p.getNatureza().getId(), p.getFonte().getId()), p);
        }
        Map<Chave, Valores> realizados = new HashMap<>();
        for (var l : realizado.somar((short) exercicio, unidadeGestoraId, posicao)) {
            realizados.merge(new Chave(l.unidadeGestoraId(), l.naturezaId(), l.fonteId()), l.valores(), Valores::mais);
        }

        List<LinhaComparativo> linhas = new ArrayList<>();
        previstas.forEach((k, p) -> linhas.add(linha(p.getUnidadeGestora(), p.getNatureza(), p.getFonte(),
                p.getValorInicial(), p.valorEm(posicao), realizados.getOrDefault(k, Valores.ZERO).liquido())));
        // Receita arrecadada sem previsão também aparece (previsto zero), para nada ficar de fora
        // (menos a que só teve lançamentos estornados por inteiro)
        realizados.forEach((k, v) -> {
            if (!previstas.containsKey(k) && (v.bruto().signum() != 0 || v.liquido().signum() != 0)) {
                linhas.add(linha(unidades.getReferenceById(k.ug()), naturezas.getReferenceById(k.natureza()),
                        fontes.getReferenceById(k.fonte()), BigDecimal.ZERO, BigDecimal.ZERO, v.liquido()));
            }
        });
        linhas.sort(Comparator.comparing((LinhaComparativo l) -> l.unidadeGestora().getCodigo())
                .thenComparing(l -> l.natureza().getCodigo())
                .thenComparing(l -> l.fonte().getCodigo()));

        BigDecimal inicial = soma(linhas, LinhaComparativo::previstoInicial);
        BigDecimal atualizado = soma(linhas, LinhaComparativo::previstoAtualizado);
        BigDecimal total = soma(linhas, LinhaComparativo::realizado);
        Valores geral = realizados.values().stream().reduce(Valores.ZERO, Valores::mais);
        return new Comparativo(exercicio, posicao, linhas, inicial, atualizado, total,
                total.subtract(atualizado), percentual(total, atualizado), geral.bruto(), geral.restituicoes(),
                geral.deducoes(), realizado.transferencias((short) exercicio, unidadeGestoraId, posicao));
    }

    private static LinhaComparativo linha(UnidadeGestora ug, NaturezaReceita n, FonteRecurso f, BigDecimal inicial,
                                          BigDecimal atualizado, BigDecimal realizado) {
        return new LinhaComparativo(ug, n, f, inicial, atualizado, realizado, realizado.subtract(atualizado),
                percentual(realizado, atualizado));
    }

    /** Realizado em % do previsto atualizado (nulo quando não há previsão). */
    private static BigDecimal percentual(BigDecimal realizado, BigDecimal previsto) {
        if (previsto.signum() == 0) return null;
        return realizado.multiply(BigDecimal.valueOf(100)).divide(previsto, 2, RoundingMode.HALF_UP);
    }

    private static BigDecimal soma(List<LinhaComparativo> linhas,
                                   java.util.function.Function<LinhaComparativo, BigDecimal> campo) {
        return linhas.stream().map(campo).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Situação dos 12 meses do exercício (aberto ou fechado), com quem fechou ou reabriu por último. */
    public record SituacaoMes(int mes, boolean fechado, String alteradoPor, java.time.Instant alteradoEm,
                              String motivoReabertura) {
    }

    @Transactional(readOnly = true)
    public List<SituacaoMes> meses(int exercicio) {
        Map<Integer, MesReceita> registrados = new HashMap<>();
        meses.findByExercicioOrderByMes((short) exercicio).forEach(m -> registrados.put((int) m.getMes(), m));
        return IntStream.rangeClosed(1, 12).mapToObj(m -> {
            MesReceita r = registrados.get(m);
            if (r == null) return new SituacaoMes(m, false, null, null, null);
            String por = r.getAlteradoPor() != null ? r.getAlteradoPor() : r.getCriadoPor();
            var quando = r.getAlteradoEm() != null ? r.getAlteradoEm() : r.getCriadoEm();
            return new SituacaoMes(m, r.isFechado(), por, quando, r.getMotivoReabertura());
        }).toList();
    }

    /** Fecha ou reabre um mês, com motivo para reabrir (tarefa "Fechamento de meses"). Repetir a situação atual não muda nada. */
    public List<SituacaoMes> definirMes(int exercicio, int mes, boolean fechado, String motivo) {
        if (mes < 1 || mes > 12) throw new RegraNegocioException("Mês inválido.");
        trava.paraFechar(exercicio);
        MesReceita m = meses.findByExercicioAndMes((short) exercicio, (short) mes)
                .orElseGet(() -> new MesReceita(exercicio, mes));
        if (m.isFechado() == fechado) return meses(exercicio);
        if (fechado) {
            m.fechar(YearMonth.now(relogio));
        } else {
            m.reabrir(motivo);
        }
        meses.saveAndFlush(m);
        return meses(exercicio);
    }

    public record LinhaMensal(int mes, boolean fechado, BigDecimal previstoInicial, BigDecimal previstoAtualizado,
                              BigDecimal realizado, BigDecimal diferenca, BigDecimal previstoAcumulado,
                              BigDecimal realizadoAcumulado, BigDecimal percentualAcumulado) {
    }

    public record ComparativoMensal(int exercicio, LocalDate ate, List<LinhaMensal> meses) {
    }

    /**
     * Previsto x realizado mês a mês, somando as previsões do filtro (UG, natureza e fonte opcionais).
     * O realizado é agrupado pelo mês de competência da receita arrecadada.
     */
    @Transactional(readOnly = true)
    public ComparativoMensal comparativoMensal(int exercicio, Long unidadeGestoraId, Long naturezaId, Long fonteId,
                                               LocalDate ate) {
        LocalDate fimAno = LocalDate.of(exercicio, 12, 31);
        LocalDate hoje = LocalDate.now(relogio);
        LocalDate posicao = ate != null ? ate : (hoje.isBefore(fimAno) ? hoje : fimAno);

        BigDecimal[] inicial = new BigDecimal[12];
        BigDecimal[] atualizado = new BigDecimal[12];
        java.util.Arrays.fill(inicial, BigDecimal.ZERO);
        java.util.Arrays.fill(atualizado, BigDecimal.ZERO);
        for (PrevisaoReceita p : previsoes.doExercicio((short) exercicio, unidadeGestoraId)) {
            if (naturezaId != null && !p.getNatureza().getId().equals(naturezaId)) continue;
            if (fonteId != null && !p.getFonte().getId().equals(fonteId)) continue;
            ValoresMensais ini = p.getMesesIniciais();
            ValoresMensais atu = p.mesesEm(posicao);
            for (int m = 1; m <= 12; m++) {
                inicial[m - 1] = inicial[m - 1].add(ini.mes(m));
                atualizado[m - 1] = atualizado[m - 1].add(atu.mes(m));
            }
        }
        Map<Integer, BigDecimal> realizados = realizado.porMes((short) exercicio, unidadeGestoraId, naturezaId,
                fonteId, posicao);
        Set<Integer> fechados = meses.mesesFechados(exercicio);

        List<LinhaMensal> linhas = new ArrayList<>();
        BigDecimal prevAcum = BigDecimal.ZERO;
        BigDecimal realAcum = BigDecimal.ZERO;
        for (int m = 1; m <= 12; m++) {
            BigDecimal real = realizados.getOrDefault(m, BigDecimal.ZERO);
            prevAcum = prevAcum.add(atualizado[m - 1]);
            realAcum = realAcum.add(real);
            linhas.add(new LinhaMensal(m, fechados.contains(m), inicial[m - 1], atualizado[m - 1], real,
                    real.subtract(atualizado[m - 1]), prevAcum, realAcum, percentual(realAcum, prevAcum)));
        }
        return new ComparativoMensal(exercicio, posicao, linhas);
    }
}
