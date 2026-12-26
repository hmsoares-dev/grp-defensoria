package br.gov.sp.defensoria.grp.frota.aplicacao;

import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegrasDoSistema;
import br.gov.sp.defensoria.grp.frota.dominio.Abastecimento;
import br.gov.sp.defensoria.grp.frota.dominio.Atestado;
import br.gov.sp.defensoria.grp.frota.dominio.Corrida;
import br.gov.sp.defensoria.grp.frota.dominio.Manutencao;
import br.gov.sp.defensoria.grp.frota.dominio.TipoAtestado;
import br.gov.sp.defensoria.grp.frota.dominio.TipoAtestado.Competencia;
import br.gov.sp.defensoria.grp.frota.dominio.Unidade;
import br.gov.sp.defensoria.grp.frota.dominio.Veiculo;
import br.gov.sp.defensoria.grp.frota.dominio.Veiculo.Propriedade;
import br.gov.sp.defensoria.grp.frota.dominio.VeiculoAtestado;
import br.gov.sp.defensoria.grp.frota.infra.AtestadoRepository;
import br.gov.sp.defensoria.grp.frota.infra.ManutencaoRepository;
import br.gov.sp.defensoria.grp.frota.infra.UnidadeRepository;
import br.gov.sp.defensoria.grp.frota.infra.VeiculoRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Painel do Departamento de Infraestrutura e Materiais: quem já enviou o atestado do mês, gastos com transporte
 * por modo (locação, aplicativo, combustível e manutenção dos próprios) e alertas de revisão.
 * Gastos: só atestados ENVIADOS; locação pelo valor mensal do veículo; manutenção concluída pela data de saída.
 */
@Service
@Transactional(readOnly = true)
public class PainelFrotaService {

    public enum SituacaoEntrega { PENDENTE, ATRASADO, RASCUNHO, ENVIADO, ENVIADO_COM_ATRASO }

    public record Entrega(Long unidadeId, String unidade, TipoAtestado tipo, int quinzena, String referencia,
                          LocalDate prazo, SituacaoEntrega situacao, Long atestadoId) {
    }

    public record Gasto(BigDecimal locacao, BigDecimal aplicativo, BigDecimal combustivel, BigDecimal manutencao) {

        static final Gasto ZERO = new Gasto(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);

        public BigDecimal total() {
            return locacao.add(aplicativo).add(combustivel).add(manutencao);
        }

        Gasto mais(Gasto o) {
            return new Gasto(locacao.add(o.locacao), aplicativo.add(o.aplicativo), combustivel.add(o.combustivel),
                    manutencao.add(o.manutencao));
        }
    }

    public record GastoMes(int mes, Gasto gasto, BigDecimal kmLocacao, int corridas, BigDecimal kmAplicativo,
                           BigDecimal litros) {
    }

    public record GastoUnidade(Long unidadeId, String unidade, Gasto gasto) {
    }

    public record AlertaVeiculo(Long veiculoId, String veiculo, String unidade, String alerta) {
    }

    public record Painel(int ano, int mes, List<Entrega> entregas, List<GastoMes> meses, List<GastoUnidade> unidades,
                         List<AlertaVeiculo> alertas) {
    }

    private final UnidadeRepository unidades;
    private final AtestadoRepository atestados;
    private final ManutencaoRepository manutencoes;
    private final VeiculoRepository veiculos;
    private final RegrasDoSistema regras;

    PainelFrotaService(UnidadeRepository unidades, AtestadoRepository atestados, ManutencaoRepository manutencoes,
                       VeiculoRepository veiculos, RegrasDoSistema regras) {
        this.regras = regras;
        this.unidades = unidades;
        this.atestados = atestados;
        this.manutencoes = manutencoes;
        this.veiculos = veiculos;
    }

    public Painel painel(int ano, int mes) {
        LocalDate hoje = AtestadoService.hoje();
        List<Unidade> todas = unidades.findAllByOrderByNome();
        Map<Long, Unidade> porId = todas.stream().collect(Collectors.toMap(Unidade::getId, Function.identity()));
        Map<Long, Veiculo> veiculosPorId = veiculos.findAll().stream()
                .collect(Collectors.toMap(Veiculo::getId, Function.identity()));
        List<Atestado> doAno = atestados.findByAnoOrderByMesAscQuinzenaAsc((short) ano);
        List<Manutencao> concluidas = manutencoes.findAll().stream()
                .filter(m -> m.getSituacao() == Manutencao.Situacao.CONCLUIDA && m.getDataSaida() != null
                        && m.getDataSaida().getYear() == ano)
                .toList();

        return new Painel(ano, mes, entregas(ano, mes, hoje, todas, doAno), meses(doAno, concluidas),
                porUnidade(mes, doAno, concluidas, porId, veiculosPorId), alertas(hoje, porId));
    }

    private List<Entrega> entregas(int ano, int mes, LocalDate hoje, List<Unidade> todas, List<Atestado> doAno) {
        Map<String, Atestado> existentes = new HashMap<>();
        for (Atestado a : doAno) {
            if (a.getMes() == mes) {
                existentes.put(a.getTipo() + "/" + a.getUnidadeId() + "/" + a.getQuinzena(), a);
            }
        }
        List<Entrega> lista = new ArrayList<>();
        for (Unidade u : todas) {
            for (TipoAtestado tipo : TipoAtestado.values()) {
                for (int q : tipo.quinzenal() ? new int[] {1, 2} : new int[] {0}) {
                    Competencia c = tipo.competencia(ano, mes, q, regras::inteiro);
                    Atestado a = existentes.get(tipo + "/" + u.getId() + "/" + q);
                    boolean devido = u.isAtiva() && u.dispoe(tipo) && !c.inicio().isAfter(hoje);
                    if (a == null && !devido) {
                        continue;
                    }
                    // o atestado já aberto guarda o prazo que valia quando foi criado
                    LocalDate prazo = a == null ? c.prazo() : a.getPrazo();
                    SituacaoEntrega s;
                    if (a == null) {
                        s = hoje.isAfter(prazo) ? SituacaoEntrega.ATRASADO : SituacaoEntrega.PENDENTE;
                    } else if (a.getSituacao() == Atestado.Situacao.RASCUNHO) {
                        s = hoje.isAfter(prazo) ? SituacaoEntrega.ATRASADO : SituacaoEntrega.RASCUNHO;
                    } else {
                        s = a.enviadoComAtraso() ? SituacaoEntrega.ENVIADO_COM_ATRASO : SituacaoEntrega.ENVIADO;
                    }
                    lista.add(new Entrega(u.getId(), u.getNome(), tipo, q, c.descricao(), prazo, s,
                            a == null ? null : a.getId()));
                }
            }
        }
        return lista;
    }

    /** Gasto atestado (enviado) de um atestado. */
    static Gasto gasto(Atestado a) {
        if (a.getSituacao() != Atestado.Situacao.ENVIADO) {
            return Gasto.ZERO;
        }
        return switch (a.getTipo()) {
            case LOCACAO -> new Gasto(soma(a.getVeiculos().stream().map(VeiculoAtestado::getValorMensal).toList()),
                    BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
            case APLICATIVO -> new Gasto(BigDecimal.ZERO, soma(a.getCorridas().stream().map(Corrida::getValor).toList()),
                    BigDecimal.ZERO, BigDecimal.ZERO);
            case COMBUSTIVEL -> new Gasto(BigDecimal.ZERO, BigDecimal.ZERO,
                    soma(a.getAbastecimentos().stream().map(Abastecimento::getValor).toList()), BigDecimal.ZERO);
        };
    }

    static BigDecimal soma(List<BigDecimal> valores) {
        return valores.stream().filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private List<GastoMes> meses(List<Atestado> doAno, List<Manutencao> concluidas) {
        List<GastoMes> lista = new ArrayList<>();
        for (int m = 1; m <= 12; m++) {
            final int mes = m;
            List<Atestado> enviados = doAno.stream()
                    .filter(a -> a.getMes() == mes && a.getSituacao() == Atestado.Situacao.ENVIADO).toList();
            Gasto g = enviados.stream().map(PainelFrotaService::gasto).reduce(Gasto.ZERO, Gasto::mais);
            BigDecimal manut = soma(concluidas.stream().filter(x -> x.getDataSaida().getMonthValue() == mes)
                    .map(Manutencao::getValor).toList());
            g = g.mais(new Gasto(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, manut));
            BigDecimal kmLoc = BigDecimal.valueOf(enviados.stream().flatMap(a -> a.getVeiculos().stream())
                    .map(VeiculoAtestado::kmRodado).filter(Objects::nonNull).mapToLong(Integer::longValue).sum());
            List<Corrida> corridas = enviados.stream().flatMap(a -> a.getCorridas().stream()).toList();
            BigDecimal kmApp = soma(corridas.stream().map(Corrida::getKm).toList());
            BigDecimal litros = soma(enviados.stream().flatMap(a -> a.getAbastecimentos().stream())
                    .map(Abastecimento::getLitros).toList());
            lista.add(new GastoMes(mes, g, kmLoc, corridas.size(), kmApp, litros));
        }
        return lista;
    }

    private List<GastoUnidade> porUnidade(int mes, List<Atestado> doAno, List<Manutencao> concluidas,
                                          Map<Long, Unidade> unidadesPorId, Map<Long, Veiculo> veiculosPorId) {
        Map<Long, Gasto> mapa = new HashMap<>();
        doAno.stream().filter(a -> a.getMes() == mes)
                .forEach(a -> mapa.merge(a.getUnidadeId(), gasto(a), Gasto::mais));
        concluidas.stream().filter(x -> x.getDataSaida().getMonthValue() == mes && x.getValor() != null)
                .forEach(x -> {
                    Veiculo v = veiculosPorId.get(x.getVeiculoId());
                    if (v != null) {
                        mapa.merge(v.getUnidadeId(),
                                new Gasto(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, x.getValor()), Gasto::mais);
                    }
                });
        return mapa.entrySet().stream()
                .filter(e -> e.getValue().total().signum() > 0)
                .map(e -> new GastoUnidade(e.getKey(), unidadesPorId.get(e.getKey()).getNome(), e.getValue()))
                .sorted(Comparator.comparing((GastoUnidade g) -> g.gasto().total()).reversed())
                .toList();
    }

    private List<AlertaVeiculo> alertas(LocalDate hoje, Map<Long, Unidade> unidadesPorId) {
        List<AlertaVeiculo> lista = new ArrayList<>();
        LocalDate limiteRevisao = hoje.plusDays(regras.inteiro(RegraSistema.FROTA_AVISO_REVISAO_DIAS, hoje));
        int kmRevisao = regras.inteiro(RegraSistema.FROTA_AVISO_REVISAO_KM, hoje);
        Map<Long, List<Manutencao>> porVeiculo = manutencoes.findAllByOrderByDataEntradaDescIdDesc().stream()
                .collect(Collectors.groupingBy(Manutencao::getVeiculoId));
        for (Veiculo v : veiculos.findAllByOrderByPlaca()) {
            if (!v.isAtivo() || v.getPropriedade() != Propriedade.PROPRIO) {
                continue;
            }
            String unidade = unidadesPorId.get(v.getUnidadeId()).getNome();
            List<Manutencao> ms = porVeiculo.getOrDefault(v.getId(), List.of());
            ms.stream().filter(m -> m.getSituacao() == Manutencao.Situacao.EM_ANDAMENTO).findFirst().ifPresent(m ->
                    lista.add(new AlertaVeiculo(v.getId(), v.descricao(), unidade,
                            "Na oficina desde " + br(m.getDataEntrada()) + " (" + rotulo(m.getTipo()) + ")")));
            ms.stream().filter(m -> m.getSituacao() == Manutencao.Situacao.AGENDADA).findFirst().ifPresent(m ->
                    lista.add(new AlertaVeiculo(v.getId(), v.descricao(), unidade,
                            rotulo(m.getTipo()) + " agendada para " + br(m.getDataEntrada())
                                    + (m.getDataEntrada().isBefore(hoje) ? " (data já passou)" : ""))));
            if (ms.isEmpty()) {
                lista.add(new AlertaVeiculo(v.getId(), v.descricao(), unidade, "Sem revisão registrada no GRP"));
                continue;
            }
            Manutencao base = ms.stream()
                    .filter(m -> m.getSituacao() == Manutencao.Situacao.CONCLUIDA
                            && (m.getProximaRevisaoData() != null || m.getProximaRevisaoKm() != null))
                    .max(Comparator.comparing(Manutencao::getDataSaida)).orElse(null);
            boolean agendada = ms.stream().anyMatch(m -> m.getSituacao() != Manutencao.Situacao.CONCLUIDA
                    && m.getTipo() == Manutencao.Tipo.REVISAO);
            if (base == null || agendada) {
                continue;
            }
            LocalDate data = base.getProximaRevisaoData();
            if (data != null && !data.isAfter(limiteRevisao)) {
                lista.add(new AlertaVeiculo(v.getId(), v.descricao(), unidade, data.isBefore(hoje)
                        ? "Revisão vencida em " + br(data) : "Revisão prevista para " + br(data)));
            }
            Integer km = base.getProximaRevisaoKm();
            if (km != null && v.getKmAtual() != null && v.getKmAtual() >= km - kmRevisao) {
                lista.add(new AlertaVeiculo(v.getId(), v.descricao(), unidade, v.getKmAtual() >= km
                        ? "Passou do km da revisão (" + mil(km) + " km; atual " + mil(v.getKmAtual()) + " km)"
                        : "Perto do km da revisão (" + mil(km) + " km; atual " + mil(v.getKmAtual()) + " km)"));
            }
        }
        return lista;
    }

    private static String rotulo(Manutencao.Tipo t) {
        return t == Manutencao.Tipo.REVISAO ? "Revisão" : "Reparo";
    }

    private static String mil(int km) {
        return java.text.NumberFormat.getIntegerInstance(java.util.Locale.forLanguageTag("pt-BR")).format(km);
    }

    private static String br(LocalDate d) {
        return d.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"));
    }
}
