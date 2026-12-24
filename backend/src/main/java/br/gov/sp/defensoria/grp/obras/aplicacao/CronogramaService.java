package br.gov.sp.defensoria.grp.obras.aplicacao;

import br.gov.sp.defensoria.grp.comum.EdicaoSimultanea;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.Versao;
import br.gov.sp.defensoria.grp.obras.dominio.ItemMedicao;
import br.gov.sp.defensoria.grp.obras.dominio.ItemPlanilha;
import br.gov.sp.defensoria.grp.obras.dominio.Medicao;
import br.gov.sp.defensoria.grp.obras.dominio.ParcelaCronograma;
import br.gov.sp.defensoria.grp.obras.infra.ParcelaCronogramaRepository;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cronograma físico-financeiro: quanto de cada etapa da planilha deve ser executado em cada mês (previsto) e quanto
 * foi medido (realizado, só medições aprovadas, no mês do fim do período medido).
 */
@Service
@Transactional
public class CronogramaService {

    public record Parcela(String etapa, YearMonth mes, BigDecimal valor) {
    }

    public record Etapa(String etapa, BigDecimal valorPlanilha, BigDecimal previsto, BigDecimal realizado,
                        BigDecimal percentualRealizado) {
    }

    public record Mes(YearMonth mes, BigDecimal previsto, BigDecimal previstoAcumulado,
                      BigDecimal percentualPrevistoAcumulado, BigDecimal realizado, BigDecimal realizadoAcumulado,
                      BigDecimal percentualRealizadoAcumulado) {
    }

    /** Realizado por etapa e mês (para a tabela do cronograma). */
    public record Realizado(String etapa, YearMonth mes, BigDecimal valor) {
    }

    public record Cronograma(BigDecimal valorTotal, List<Etapa> etapas, List<Parcela> parcelas,
                             List<Realizado> realizados, List<Mes> meses, List<String> avisos, Versao versao) {
    }

    private final ObrasService obras;
    private final MedicaoService medicoes;
    private final ParcelaCronogramaRepository parcelas;

    CronogramaService(ObrasService obras, MedicaoService medicoes, ParcelaCronogramaRepository parcelas) {
        this.obras = obras;
        this.medicoes = medicoes;
        this.parcelas = parcelas;
    }

    private static String moeda(BigDecimal v) {
        return NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pt-BR")).format(v);
    }

    /** Valor de cada etapa na planilha, na ordem em que aparece. */
    private static Map<String, BigDecimal> etapas(List<ItemPlanilha> planilha) {
        Map<String, BigDecimal> m = new LinkedHashMap<>();
        planilha.forEach(i -> m.merge(i.linha().etapa(), i.linha().precoTotal(), BigDecimal::add));
        return m;
    }

    private List<Parcela> previstas(Long obraId) {
        return parcelas.findByObraIdOrderByMesAscEtapaAsc(obraId).stream()
                .map(p -> new Parcela(p.getEtapa(), YearMonth.from(p.getMes()), p.getValor())).toList();
    }

    /** O cronograma é trocado inteiro a cada gravação, então a versão dele vem do conteúdo. */
    private static Versao versao(Long obraId, List<Parcela> previstas) {
        return Versao.doConteudo("Cronograma:" + obraId, previstas.stream()
                .map(p -> p.etapa() + "|" + p.mes() + "|" + p.valor().stripTrailingZeros().toPlainString()).toArray());
    }

    @Transactional(readOnly = true)
    public Cronograma consultar(Long obraId) {
        obras.obra(obraId);
        List<ItemPlanilha> planilha = medicoes.planilha(obraId);
        Map<String, BigDecimal> etapas = etapas(planilha);
        BigDecimal total = etapas.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        Map<Long, ItemPlanilha> porId = new HashMap<>();
        planilha.forEach(i -> porId.put(i.getId(), i));

        List<Parcela> previstas = previstas(obraId);

        Map<String, Map<YearMonth, BigDecimal>> realizado = new LinkedHashMap<>();
        for (Medicao m : medicoes.medicoes(obraId)) {
            if (!m.aprovada()) {
                continue;
            }
            YearMonth mes = YearMonth.from(m.getPeriodoFim());
            for (ItemMedicao i : m.getItens()) {
                ItemPlanilha p = porId.get(i.getItemPlanilhaId());
                if (p != null) {
                    realizado.computeIfAbsent(p.linha().etapa(), k -> new HashMap<>())
                            .merge(mes, MedicaoService.valor(i.getQuantidade(), p.linha().precoUnitario()),
                                    BigDecimal::add);
                }
            }
        }
        List<Realizado> realizados = new ArrayList<>();
        realizado.forEach((etapa, porMes) -> porMes.forEach((mes, v) -> realizados.add(new Realizado(etapa, mes, v))));

        // etapas
        List<Etapa> listaEtapas = new ArrayList<>();
        List<String> avisos = new ArrayList<>();
        etapas.forEach((etapa, valor) -> {
            BigDecimal prev = previstas.stream().filter(p -> p.etapa().equals(etapa)).map(Parcela::valor)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal real = realizado.getOrDefault(etapa, Map.of()).values().stream()
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            listaEtapas.add(new Etapa(etapa, valor, prev, real, MedicaoService.percentual(real, valor)));
            if (!previstas.isEmpty() && prev.compareTo(valor) != 0) {
                avisos.add("Etapa " + etapa + ": o cronograma prevê " + moeda(prev) + ", mas a etapa vale "
                        + moeda(valor) + " na planilha.");
            }
        });
        Set<String> foraDaPlanilha = new TreeSet<>();
        previstas.stream().map(Parcela::etapa).filter(e -> !etapas.containsKey(e)).forEach(foraDaPlanilha::add);
        foraDaPlanilha.forEach(e -> avisos.add("A etapa " + e + " está no cronograma, mas não está mais na planilha."));

        // meses: do primeiro ao último com previsto ou realizado, sem buracos
        TreeSet<YearMonth> todos = new TreeSet<>();
        previstas.forEach(p -> todos.add(p.mes()));
        realizados.forEach(r -> todos.add(r.mes()));
        List<Mes> meses = new ArrayList<>();
        if (!todos.isEmpty()) {
            BigDecimal prevAcu = BigDecimal.ZERO;
            BigDecimal realAcu = BigDecimal.ZERO;
            for (YearMonth mes = todos.first(); !mes.isAfter(todos.last()); mes = mes.plusMonths(1)) {
                YearMonth m = mes;
                BigDecimal prev = previstas.stream().filter(p -> p.mes().equals(m)).map(Parcela::valor)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                BigDecimal real = realizados.stream().filter(r -> r.mes().equals(m)).map(Realizado::valor)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                prevAcu = prevAcu.add(prev);
                realAcu = realAcu.add(real);
                meses.add(new Mes(m, prev, prevAcu, MedicaoService.percentual(prevAcu, total), real, realAcu,
                        MedicaoService.percentual(realAcu, total)));
            }
        }
        return new Cronograma(total, listaEtapas, previstas, realizados, meses, avisos, versao(obraId, previstas));
    }

    /** Troca o cronograma inteiro (valores zero ficam de fora). */
    public Cronograma salvar(Long obraId, List<Parcela> novas) {
        obras.obra(obraId);
        Map<String, BigDecimal> etapas = etapas(medicoes.planilha(obraId));
        if (etapas.isEmpty()) {
            throw new RegraNegocioException("Importe a planilha orçamentária antes de montar o cronograma.");
        }
        Set<String> chaves = new HashSet<>();
        List<ParcelaCronograma> gravar = new ArrayList<>();
        for (Parcela p : novas) {
            if (p.etapa() == null || p.mes() == null || p.valor() == null) {
                throw new RegraNegocioException("Cada valor do cronograma precisa de etapa, mês e valor.");
            }
            if (!etapas.containsKey(p.etapa())) {
                throw new RegraNegocioException("A etapa " + p.etapa() + " não está na planilha da obra.");
            }
            if (p.valor().signum() < 0) {
                throw new RegraNegocioException("O valor previsto não pode ser negativo.");
            }
            if (!chaves.add(p.etapa() + "|" + p.mes())) {
                throw new RegraNegocioException("A etapa " + p.etapa() + " aparece duas vezes no mesmo mês.");
            }
            if (p.valor().signum() > 0) {
                gravar.add(new ParcelaCronograma(obraId, p.etapa(), p.mes().atDay(1),
                        p.valor().setScale(2, java.math.RoundingMode.HALF_UP)));
            }
        }
        parcelas.travar(obraId);
        EdicaoSimultanea.conferirConteudo(versao(obraId, previstas(obraId)));
        parcelas.excluirDaObra(obraId);
        parcelas.saveAll(gravar);
        return consultar(obraId);
    }
}
