package br.gov.sp.defensoria.grp.obras.aplicacao;

import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.obras.dominio.ItemMedicao;
import br.gov.sp.defensoria.grp.obras.dominio.ItemPlanilha;
import br.gov.sp.defensoria.grp.obras.dominio.Medicao;
import br.gov.sp.defensoria.grp.obras.infra.ItemPlanilhaRepository;
import br.gov.sp.defensoria.grp.obras.infra.MedicaoRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.data.domain.AuditorAware;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Medições da obra: quantidades executadas por item da planilha contratada. A quantidade acumulada de um item
 * (todas as medições) não pode passar da contratada; aditivos de quantidade entram trocando a planilha antes da
 * primeira medição.
 */
@Service
@Transactional
public class MedicaoService {

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** Medição com o valor medido no período e o acumulado até ela. */
    public record Resumo(Medicao medicao, BigDecimal valor, BigDecimal valorAcumulado, BigDecimal percentualAcumulado) {
    }

    /** Uma linha do boletim: item da planilha com o anterior, o desta medição, o acumulado e o saldo. */
    public record Linha(ItemPlanilha item, BigDecimal anterior, BigDecimal nesta, BigDecimal acumulado,
                        BigDecimal saldo, BigDecimal valorNesta, BigDecimal valorAcumulado) {
    }

    public record Boletim(Resumo resumo, List<Linha> linhas, BigDecimal valorContratado) {
    }

    private final ObrasService obras;
    private final MedicaoRepository medicoes;
    private final ItemPlanilhaRepository itens;
    private final AuditorAware<String> auditor;

    MedicaoService(ObrasService obras, MedicaoRepository medicoes, ItemPlanilhaRepository itens,
                   AuditorAware<String> auditor) {
        this.obras = obras;
        this.medicoes = medicoes;
        this.itens = itens;
        this.auditor = auditor;
    }

    static BigDecimal valor(BigDecimal quantidade, BigDecimal precoUnitario) {
        return quantidade.multiply(precoUnitario).setScale(2, RoundingMode.HALF_UP);
    }

    static BigDecimal percentual(BigDecimal parte, BigDecimal total) {
        if (total == null || total.signum() == 0) {
            return BigDecimal.ZERO;
        }
        return parte.multiply(BigDecimal.valueOf(100)).divide(total, 2, RoundingMode.HALF_UP);
    }

    private static String quantidade(BigDecimal q) {
        NumberFormat f = NumberFormat.getNumberInstance(Locale.forLanguageTag("pt-BR"));
        f.setMinimumFractionDigits(2);
        f.setMaximumFractionDigits(2);
        return f.format(q);
    }

    @Transactional(readOnly = true)
    public List<Medicao> medicoes(Long obraId) {
        return medicoes.findByObraIdOrderByNumero(obraId);
    }

    @Transactional(readOnly = true)
    public List<ItemPlanilha> planilha(Long obraId) {
        return itens.findByObraIdOrderByOrdem(obraId);
    }

    @Transactional(readOnly = true)
    public List<Resumo> listar(Long obraId) {
        obras.obra(obraId);
        Map<Long, ItemPlanilha> porId = porId(obraId);
        BigDecimal contratado = total(porId.values());
        List<Resumo> r = new ArrayList<>();
        BigDecimal acumulado = BigDecimal.ZERO;
        for (Medicao m : medicoes(obraId)) {
            BigDecimal v = valorDa(m, porId);
            acumulado = acumulado.add(v);
            r.add(new Resumo(m, v, acumulado, percentual(acumulado, contratado)));
        }
        return r;
    }

    /** Valor medido (quantidade × preço unitário com BDI) de uma medição. */
    static BigDecimal valorDa(Medicao m, Map<Long, ItemPlanilha> porId) {
        BigDecimal v = BigDecimal.ZERO;
        for (ItemMedicao i : m.getItens()) {
            ItemPlanilha p = porId.get(i.getItemPlanilhaId());
            if (p != null) {
                v = v.add(valor(i.getQuantidade(), p.linha().precoUnitario()));
            }
        }
        return v;
    }

    private Map<Long, ItemPlanilha> porId(Long obraId) {
        Map<Long, ItemPlanilha> m = new java.util.LinkedHashMap<>();
        planilha(obraId).forEach(i -> m.put(i.getId(), i));
        return m;
    }

    private static BigDecimal total(java.util.Collection<ItemPlanilha> itens) {
        return itens.stream().map(i -> i.linha().precoTotal()).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Transactional(readOnly = true)
    public Medicao medicao(Long obraId, Long medicaoId) {
        return medicoes.findById(medicaoId).filter(m -> m.getObraId().equals(obraId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Medição não encontrada."));
    }

    @Transactional(readOnly = true)
    public Boletim boletim(Long obraId, Long medicaoId) {
        Medicao m = medicao(obraId, medicaoId);
        Map<Long, ItemPlanilha> porId = porId(obraId);
        Map<Long, BigDecimal> anterior = new HashMap<>();
        for (Medicao outra : medicoes(obraId)) {
            if (outra.getNumero() < m.getNumero()) {
                outra.getItens().forEach(i -> anterior.merge(i.getItemPlanilhaId(), i.getQuantidade(), BigDecimal::add));
            }
        }
        Map<Long, BigDecimal> nesta = new HashMap<>();
        m.getItens().forEach(i -> nesta.put(i.getItemPlanilhaId(), i.getQuantidade()));
        List<Linha> linhas = new ArrayList<>();
        for (ItemPlanilha p : porId.values()) {
            ItemPlanilha.Linha l = p.linha();
            BigDecimal ant = anterior.getOrDefault(p.getId(), BigDecimal.ZERO);
            BigDecimal nes = nesta.getOrDefault(p.getId(), BigDecimal.ZERO);
            BigDecimal acu = ant.add(nes);
            linhas.add(new Linha(p, ant, nes, acu, l.quantidade().subtract(acu), valor(nes, l.precoUnitario()),
                    valor(acu, l.precoUnitario())));
        }
        Resumo resumo = listar(obraId).stream().filter(x -> x.medicao().getId().equals(medicaoId)).findFirst()
                .orElseThrow();
        return new Boletim(resumo, linhas, total(porId.values()));
    }

    /** Linhas para lançar uma medição nova: o "anterior" é tudo o que já foi medido. */
    @Transactional(readOnly = true)
    public List<Linha> linhasNova(Long obraId) {
        obras.obra(obraId);
        Map<Long, BigDecimal> anterior = new HashMap<>();
        medicoes(obraId).forEach(m -> m.getItens()
                .forEach(i -> anterior.merge(i.getItemPlanilhaId(), i.getQuantidade(), BigDecimal::add)));
        List<Linha> linhas = new ArrayList<>();
        for (ItemPlanilha p : planilha(obraId)) {
            ItemPlanilha.Linha l = p.linha();
            BigDecimal ant = anterior.getOrDefault(p.getId(), BigDecimal.ZERO);
            linhas.add(new Linha(p, ant, BigDecimal.ZERO, ant, l.quantidade().subtract(ant), BigDecimal.ZERO,
                    valor(ant, l.precoUnitario())));
        }
        return linhas;
    }

    public Medicao incluir(Long obraId, java.time.LocalDate inicio, java.time.LocalDate fim, String observacao,
                           Map<Long, BigDecimal> quantidades) {
        obras.obra(obraId);
        if (!itens.existsByObraId(obraId)) {
            throw new RegraNegocioException("Importe a planilha orçamentária antes de lançar medições.");
        }
        int numero = medicoes(obraId).stream().mapToInt(Medicao::getNumero).max().orElse(0) + 1;
        Medicao m = new Medicao(obraId, numero);
        m.alterar(inicio, fim, observacao, quantidades);
        validar(obraId, m);
        return medicoes.save(m);
    }

    public Medicao alterar(Long obraId, Long medicaoId, java.time.LocalDate inicio, java.time.LocalDate fim,
                           String observacao, Map<Long, BigDecimal> quantidades) {
        Medicao m = medicao(obraId, medicaoId);
        m.alterar(inicio, fim, observacao, quantidades);
        validar(obraId, m);
        return m;
    }

    /** Período sem sobrepor outra medição, itens da planilha da obra e acumulado até a quantidade contratada. */
    private void validar(Long obraId, Medicao m) {
        Map<Long, ItemPlanilha> porId = porId(obraId);
        Map<Long, BigDecimal> acumulado = new HashMap<>();
        for (Medicao outra : medicoes(obraId)) {
            if (outra == m || (m.getId() != null && m.getId().equals(outra.getId()))) {
                continue;
            }
            if (!outra.getPeriodoFim().isBefore(m.getPeriodoInicio())
                    && !outra.getPeriodoInicio().isAfter(m.getPeriodoFim())) {
                throw new RegraNegocioException("O período se sobrepõe ao da medição " + outra.getNumero() + " ("
                        + DATA.format(outra.getPeriodoInicio()) + " a " + DATA.format(outra.getPeriodoFim()) + ").");
            }
            outra.getItens().forEach(i -> acumulado.merge(i.getItemPlanilhaId(), i.getQuantidade(), BigDecimal::add));
        }
        List<String> erros = new ArrayList<>();
        for (ItemMedicao i : m.getItens()) {
            ItemPlanilha p = porId.get(i.getItemPlanilhaId());
            if (p == null) {
                throw new RegraNegocioException("Há item que não é da planilha desta obra.");
            }
            BigDecimal total = acumulado.getOrDefault(p.getId(), BigDecimal.ZERO).add(i.getQuantidade());
            ItemPlanilha.Linha l = p.linha();
            if (total.compareTo(l.quantidade()) > 0) {
                erros.add("Item " + l.codigo() + " (" + l.descricao() + "): o acumulado medido ("
                        + quantidade(total) + " " + l.unidade() + ") passa da quantidade contratada ("
                        + quantidade(l.quantidade()) + " " + l.unidade() + ").");
            }
        }
        if (!erros.isEmpty()) {
            throw new RegraNegocioException(String.join(" ", erros.subList(0, Math.min(erros.size(), 10))));
        }
    }

    public Medicao aprovar(Long obraId, Long medicaoId) {
        Medicao m = medicao(obraId, medicaoId);
        m.aprovar(auditor.getCurrentAuditor().orElse("sistema"));
        return m;
    }

    public Medicao reabrir(Long obraId, Long medicaoId) {
        Medicao m = medicao(obraId, medicaoId);
        boolean posteriorAprovada = medicoes(obraId).stream()
                .anyMatch(o -> o.getNumero() > m.getNumero() && o.aprovada());
        if (posteriorAprovada) {
            throw new RegraNegocioException("Reabra antes as medições aprovadas depois desta.");
        }
        m.reabrir();
        return m;
    }

    public void excluir(Long obraId, Long medicaoId) {
        Medicao m = medicao(obraId, medicaoId);
        m.exigirRascunho();
        int ultima = medicoes(obraId).stream().mapToInt(Medicao::getNumero).max().orElse(0);
        if (m.getNumero() != ultima) {
            throw new RegraNegocioException("Só a última medição pode ser excluída (a numeração não pode ter buraco).");
        }
        medicoes.delete(m);
    }

    /** Boletim de medição em Excel, para assinar e anexar ao processo. */
    @Transactional(readOnly = true)
    public byte[] boletimXlsx(Long obraId, Long medicaoId, String titulo) {
        return BoletimMedicaoXlsx.gerar(boletim(obraId, medicaoId), titulo);
    }
}
