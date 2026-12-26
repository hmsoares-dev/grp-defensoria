package br.gov.sp.defensoria.grp.obras.aplicacao;

import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegrasDoSistema;
import br.gov.sp.defensoria.grp.contratos.ContratosParaObras.Contrato;
import br.gov.sp.defensoria.grp.obras.aplicacao.ObrasService.GrupoSituacao;
import br.gov.sp.defensoria.grp.obras.aplicacao.ObrasService.ObraComContrato;
import br.gov.sp.defensoria.grp.obras.dominio.Medicao;
import br.gov.sp.defensoria.grp.obras.dominio.Obra;
import br.gov.sp.defensoria.grp.obras.dominio.Recebimento;
import br.gov.sp.defensoria.grp.obras.dominio.RegistroDiario;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Painel de obras: andamento físico-financeiro, prazos, recebimento e pendências de todas as obras. */
@Service
@Transactional(readOnly = true)
public class PainelObrasService {

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public record Linha(ObraComContrato obra, LocalDate dataPrevistaTermino, BigDecimal valorPlanilha,
                        BigDecimal percentualPrevisto, BigDecimal percentualMedido, BigDecimal valorMedido,
                        LocalDate ultimaMedicao, long medicoesRascunho, LocalDate ultimoDiario,
                        LocalDate recebimentoProvisorio, LocalDate recebimentoDefinitivo, LocalDate garantiaAte,
                        int pendenciasTce, List<String> alertas) {
    }

    private final ObrasService obras;
    private final CronogramaService cronogramas;
    private final MedicaoService medicoes;
    private final DiarioService diario;
    private final RecebimentoService recebimentos;
    private final AudespService audesp;
    private final RegrasDoSistema regras;

    PainelObrasService(ObrasService obras, CronogramaService cronogramas, MedicaoService medicoes,
                       DiarioService diario, RecebimentoService recebimentos, AudespService audesp,
                       RegrasDoSistema regras) {
        this.regras = regras;
        this.obras = obras;
        this.cronogramas = cronogramas;
        this.medicoes = medicoes;
        this.diario = diario;
        this.recebimentos = recebimentos;
        this.audesp = audesp;
    }

    public static LocalDate dataPrevistaTermino(Obra o, Contrato c) {
        if (o.getDataInicioObra() != null && o.getPrazoExecucaoDias() != null) {
            return o.getDataInicioObra().plusDays(o.getPrazoExecucaoDias() - 1L);
        }
        return c.dataFinalAtual() != null ? c.dataFinalAtual() : c.dataFinal();
    }

    public List<Linha> painel(Long unidadeGestoraId) {
        return painel(unidadeGestoraId, LocalDate.now());
    }

    List<Linha> painel(Long unidadeGestoraId, LocalDate hoje) {
        List<ObraComContrato> lista = obras.pesquisar(null, null, unidadeGestoraId);
        Map<Long, List<Recebimento>> receb = recebimentos.deObras(lista.stream().map(x -> x.obra().getId()).toList())
                .stream().collect(Collectors.groupingBy(Recebimento::getObraId));
        BigDecimal desvioAlerta = regras.numero(RegraSistema.OBRA_ALERTA_DESVIO, hoje);
        int diasSemDiario = regras.inteiro(RegraSistema.OBRA_ALERTA_DIARIO, hoje);
        YearMonth mesAtual = YearMonth.from(hoje);
        List<Linha> linhas = new ArrayList<>();
        for (ObraComContrato x : lista) {
            Long id = x.obra().getId();
            CronogramaService.Cronograma cron = cronogramas.consultar(id);
            BigDecimal previsto = cron.meses().stream().filter(m -> !m.mes().isAfter(mesAtual))
                    .reduce((a, b) -> b).map(CronogramaService.Mes::percentualPrevistoAcumulado)
                    .orElse(cron.meses().isEmpty() ? null : BigDecimal.ZERO);
            List<MedicaoService.Resumo> meds = medicoes.listar(id);
            List<MedicaoService.Resumo> aprovadas = meds.stream().filter(m -> m.medicao().aprovada()).toList();
            BigDecimal valorMedido = aprovadas.stream().map(MedicaoService.Resumo::valor)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal medido = cron.valorTotal().signum() == 0 ? null
                    : MedicaoService.percentual(valorMedido, cron.valorTotal());
            LocalDate ultimaMedicao = aprovadas.isEmpty() ? null : aprovadas.getLast().medicao().getPeriodoFim();
            long rascunhos = meds.size() - aprovadas.size();
            LocalDate ultimoDiario = diario.listar(id).stream().findFirst().map(RegistroDiario::getData).orElse(null);
            Map<Recebimento.Tipo, Recebimento> r = receb.getOrDefault(id, List.of()).stream()
                    .collect(Collectors.toMap(Recebimento::getTipo, Function.identity()));
            Recebimento prov = r.get(Recebimento.Tipo.PROVISORIO);
            Recebimento def = r.get(Recebimento.Tipo.DEFINITIVO);
            int pendencias = (int) audesp.conferencia(id).stream().filter(d -> !d.pendencias().isEmpty()).count();
            LocalDate termino = dataPrevistaTermino(x.obra(), x.contrato());

            GrupoSituacao grupo = GrupoSituacao.de(x.situacaoAtual());
            boolean ativa = grupo != GrupoSituacao.ENCERRADA && def == null;
            List<String> alertas = new ArrayList<>();
            if (ativa && prov == null && termino != null && termino.isBefore(hoje)) {
                alertas.add("Prazo de execução vencido em " + DATA.format(termino) + ".");
            }
            if (ativa && previsto != null && medido != null && previsto.subtract(medido).compareTo(desvioAlerta) > 0) {
                alertas.add("Medido (" + pct(medido) + ") abaixo do previsto (" + pct(previsto) + ").");
            }
            if (ativa && prov == null && (grupo == GrupoSituacao.EM_EXECUCAO || grupo == GrupoSituacao.ATRASADA)) {
                if (ultimoDiario == null) {
                    alertas.add("Diário de obra sem nenhum registro.");
                } else if (ChronoUnit.DAYS.between(ultimoDiario, hoje) > diasSemDiario) {
                    alertas.add("Diário de obra sem registro desde " + DATA.format(ultimoDiario) + ".");
                }
            }
            if (rascunhos > 0) {
                alertas.add(rascunhos + " medição(ões) em rascunho.");
            }
            if (prov != null && def == null && hoje.isAfter(prov.prazoDefinitivo())) {
                alertas.add("Recebimento definitivo atrasado (prazo " + DATA.format(prov.prazoDefinitivo()) + ").");
            }
            if (pendencias > 0) {
                alertas.add(pendencias + " documento(s) do TCE-SP com pendência.");
            }
            linhas.add(new Linha(x, termino, cron.valorTotal(), previsto, medido, valorMedido, ultimaMedicao,
                    rascunhos, ultimoDiario, prov == null ? null : prov.getDataRecebimento(),
                    def == null ? null : def.getDataRecebimento(), def == null ? null : def.garantiaAte(), pendencias,
                    alertas));
        }
        return linhas;
    }

    private static String pct(BigDecimal v) {
        return v.setScale(1, java.math.RoundingMode.HALF_UP).toPlainString().replace('.', ',') + "%";
    }
}
