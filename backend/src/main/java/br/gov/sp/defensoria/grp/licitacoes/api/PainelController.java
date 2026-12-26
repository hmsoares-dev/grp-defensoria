package br.gov.sp.defensoria.grp.licitacoes.api;

import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegrasDoSistema;
import br.gov.sp.defensoria.grp.licitacoes.aplicacao.PlanejamentoService;
import br.gov.sp.defensoria.grp.licitacoes.aplicacao.PlanejamentoService.Execucao;
import br.gov.sp.defensoria.grp.licitacoes.aplicacao.PlanejamentoService.ExecucaoItem;
import br.gov.sp.defensoria.grp.licitacoes.aplicacao.PncpService;
import br.gov.sp.defensoria.grp.licitacoes.aplicacao.ProcessosService;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Demanda;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.SituacaoDemanda;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.SituacaoItem;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.SituacaoProcesso;
import br.gov.sp.defensoria.grp.licitacoes.dominio.ItemPca;
import br.gov.sp.defensoria.grp.licitacoes.dominio.ItemProcesso;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Pca;
import br.gov.sp.defensoria.grp.licitacoes.dominio.ProcessoContratacao;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Painel do planejamento e das licitações de um ano: PCA x execução, demandas, processos por fase e PNCP. */
@RestController
@RequestMapping("/api/v1/licitacoes/painel")
@Transactional(readOnly = true)
class PainelController {

    record Valores(int itens, BigDecimal valor) {
    }

    record Aviso(String tipo, String mensagem, String link) {
    }

    record PainelDto(int ano, Valores planejado, Map<Execucao, Valores> execucao, Map<SituacaoDemanda, Integer> demandas,
                     Map<String, Integer> processosPorFase, Map<SituacaoProcesso, Integer> processosPorSituacao,
                     BigDecimal valorEmContratacao, BigDecimal valorHomologado, BigDecimal economia, List<Aviso> avisos) {
    }

    private final PlanejamentoService planejamento;
    private final ProcessosService processos;
    private final PncpService pncp;
    private final RegrasDoSistema regras;

    PainelController(PlanejamentoService planejamento, ProcessosService processos, PncpService pncp,
                     RegrasDoSistema regras) {
        this.regras = regras;
        this.planejamento = planejamento;
        this.processos = processos;
        this.pncp = pncp;
    }

    @GetMapping
    PainelDto painel(@RequestParam(required = false) Integer ano, @RequestParam(required = false) Long unidadeGestoraId) {
        int a = ano == null ? LocalDate.now().getYear() : ano;
        List<Aviso> avisos = new ArrayList<>();

        List<Pca> pcas = planejamento.pcas().stream().filter(p -> p.getAno() == a
                && (unidadeGestoraId == null || p.getUnidadeGestora().getId().equals(unidadeGestoraId))).toList();
        List<ItemPca> itens = pcas.stream().flatMap(p -> planejamento.itensDoPca(p.getId()).stream())
                .filter(i -> !i.isExcluido()).toList();
        Map<Long, ExecucaoItem> exec = planejamento.execucao(itens);
        Map<Execucao, Valores> porExecucao = new LinkedHashMap<>();
        for (Execucao e : Execucao.values()) {
            List<ItemPca> grupo = itens.stream().filter(i -> exec.get(i.getId()).execucao() == e).toList();
            porExecucao.put(e, new Valores(grupo.size(), grupo.stream().map(ItemPca::getValorTotal).reduce(BigDecimal.ZERO, BigDecimal::add)));
        }
        for (Pca p : pcas) {
            if (pncp.pcaPendente(p)) {
                avisos.add(new Aviso("PNCP", "PCA " + p.getAno() + " da UG " + p.getUnidadeGestora().getCodigo()
                        + (p.publicado() ? " tem alterações a enviar ao PNCP." : " está aprovado e ainda não foi publicado no PNCP."),
                        "/pca/planos/" + p.getId()));
            }
        }
        LocalDate hoje = LocalDate.now();
        int antecedencia = regras.inteiro(RegraSistema.PCA_AVISO_SEM_PROCESSO, hoje);
        long atrasados = itens.stream().filter(i -> exec.get(i.getId()).execucao() == Execucao.NAO_INICIADO
                && i.getDataDesejada().isBefore(hoje.plusDays(antecedencia))).count();
        if (atrasados > 0) {
            avisos.add(new Aviso("PCA", atrasados + " item(ns) do PCA com data da conclusão da contratação nos próximos " + antecedencia + " dias (ou já vencida) ainda sem processo de contratação.",
                    pcas.size() == 1 ? "/pca/planos/" + pcas.getFirst().getId() : "/pca"));
        }

        List<Demanda> demandas = planejamento.demandas(a).stream().filter(d -> unidadeGestoraId == null
                || d.getUnidadeGestora().getId().equals(unidadeGestoraId)).toList();
        Map<SituacaoDemanda, Integer> porSituacao = new LinkedHashMap<>();
        for (SituacaoDemanda s : SituacaoDemanda.values()) {
            porSituacao.put(s, (int) demandas.stream().filter(d -> d.getSituacao() == s).count());
        }
        if (porSituacao.get(SituacaoDemanda.ENVIADA) > 0) {
            avisos.add(new Aviso("DEMANDAS", porSituacao.get(SituacaoDemanda.ENVIADA) + " demanda(s) aguardando análise para o PCA.",
                    "/pca/demandas?situacao=ENVIADA"));
        }

        List<ProcessoContratacao> lista = processos.processos().stream().filter(p -> p.getAno() == a
                && (unidadeGestoraId == null || p.getUnidadeGestora().getId().equals(unidadeGestoraId))).toList();
        Map<String, Integer> porFase = new LinkedHashMap<>();
        Map<SituacaoProcesso, Integer> porSit = new LinkedHashMap<>();
        BigDecimal emContratacao = BigDecimal.ZERO;
        BigDecimal homologado = BigDecimal.ZERO;
        BigDecimal estimadoDosHomologados = BigDecimal.ZERO;
        for (ProcessoContratacao p : lista) {
            porSit.merge(p.getSituacao(), 1, Integer::sum);
            List<ItemProcesso> its = processos.itens(p.getId());
            if (!p.getSituacao().encerrada()) {
                porFase.merge(p.getFase().nome(p.getForma()), 1, Integer::sum);
                emContratacao = emContratacao.add(its.stream().map(ItemProcesso::valorTotalEstimado)
                        .filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add));
            }
            for (ItemProcesso i : its) {
                if (i.getSituacao() == SituacaoItem.HOMOLOGADO) {
                    homologado = homologado.add(i.valorTotalHomologado());
                    if (i.valorTotalEstimado() != null) {
                        estimadoDosHomologados = estimadoDosHomologados.add(
                                i.getValorUnitarioEstimado().multiply(i.getQuantidadeHomologada()));
                    }
                }
            }
            if (pncp.processoPendente(p)) {
                avisos.add(new Aviso("PNCP", "Processo " + p.numeroAno() + " (" + p.getProcessoAdministrativo()
                        + ") tem informações a enviar ao PNCP.", "/licitacoes/processos/" + p.getId() + "?aba=pncp"));
            }
            if (p.getSituacao() == SituacaoProcesso.EM_ANDAMENTO && p.getDataEncerramentoProposta() != null
                    && p.getFase().ordinal() <= br.gov.sp.defensoria.grp.licitacoes.dominio.Fase.PROPOSTAS.ordinal()
                    && p.getDataEncerramentoProposta().toLocalDate().isBefore(hoje)) {
                avisos.add(new Aviso("FASE", "Processo " + p.numeroAno() + ": o prazo de propostas acabou em "
                        + p.getDataEncerramentoProposta().toLocalDate().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))
                        + "; registre o andamento.", "/licitacoes/processos/" + p.getId() + "?aba=fases"));
            }
        }
        BigDecimal planejadoTotal = itens.stream().map(ItemPca::getValorTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new PainelDto(a, new Valores(itens.size(), planejadoTotal), porExecucao, porSituacao, porFase, porSit,
                emContratacao, homologado, estimadoDosHomologados.subtract(homologado).max(BigDecimal.ZERO), avisos);
    }
}
