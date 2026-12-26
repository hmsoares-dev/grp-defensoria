package br.gov.sp.defensoria.grp.imoveis.aplicacao;

import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegrasDoSistema;
import br.gov.sp.defensoria.grp.contratos.ContratosParaImoveis;
import br.gov.sp.defensoria.grp.contratos.ContratosParaImoveis.PagamentoMes;
import br.gov.sp.defensoria.grp.contratos.ContratosParaImoveis.Reajuste;
import br.gov.sp.defensoria.grp.contratos.ContratosParaObras.Contrato;
import br.gov.sp.defensoria.grp.imoveis.dominio.ContratoImovel;
import br.gov.sp.defensoria.grp.imoveis.dominio.Documento;
import br.gov.sp.defensoria.grp.imoveis.dominio.Fatura;
import br.gov.sp.defensoria.grp.imoveis.dominio.Gasto;
import br.gov.sp.defensoria.grp.imoveis.dominio.Imovel;
import br.gov.sp.defensoria.grp.imoveis.dominio.ItemApoioImovel;
import br.gov.sp.defensoria.grp.imoveis.dominio.ObraImovel;
import br.gov.sp.defensoria.grp.imoveis.dominio.Ocupacao;
import br.gov.sp.defensoria.grp.imoveis.dominio.Servico;
import br.gov.sp.defensoria.grp.imoveis.dominio.Vistoria;
import br.gov.sp.defensoria.grp.imoveis.infra.ContratoImovelRepository;
import br.gov.sp.defensoria.grp.imoveis.infra.DocumentoImovelRepository;
import br.gov.sp.defensoria.grp.imoveis.infra.FaturaRepository;
import br.gov.sp.defensoria.grp.imoveis.infra.GastoRepository;
import br.gov.sp.defensoria.grp.imoveis.infra.ImovelRepository;
import br.gov.sp.defensoria.grp.imoveis.infra.ObraImovelRepository;
import br.gov.sp.defensoria.grp.imoveis.infra.ServicoRepository;
import br.gov.sp.defensoria.grp.imoveis.infra.VistoriaRepository;
import br.gov.sp.defensoria.grp.obras.ObrasParaImoveis;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Quanto custa cada Unidade: junta os pagamentos dos contratos ligados ao imóvel (na parte que cabe a ele),
 * as faturas das contas de consumo, os gastos de implantação e adaptação e os pagamentos das obras.
 * Também monta o painel de todas as Unidades e os avisos (AVCB vencendo, vistoria atrasada, reajuste...).
 */
@Service
@Transactional(readOnly = true)
public class CustoImovelService {

    /** Grupo de custo. Custeio = o que se paga para manter a Unidade; investimento = construir, reformar, equipar. */
    public enum Grupo {
        LOCACAO("Locação", true), CONTRATOS("Outros contratos", true), CONTAS("Contas de consumo", true),
        GASTOS("Implantação e adaptação", false), OBRAS("Obras", false);

        private final String descricao;
        private final boolean custeio;

        Grupo(String descricao, boolean custeio) {
            this.descricao = descricao;
            this.custeio = custeio;
        }

        public String descricao() {
            return descricao;
        }

        public boolean custeio() {
            return custeio;
        }
    }

    /** Um valor que entra no custo da Unidade, no mês em que foi pago (ou na competência, para faturas). */
    public record Lancamento(Long imovelId, int ano, int mes, Grupo grupo, String descricao, BigDecimal valor) {
    }

    public record Ano(int ano, Map<Grupo, BigDecimal> porGrupo, BigDecimal custeio, BigDecimal investimento,
                      BigDecimal total) {
    }

    public record Detalhe(Grupo grupo, String descricao, BigDecimal valor) {
    }

    public record Custo(List<Ano> anos, List<Detalhe> detalhes, BigDecimal totalCusteio, BigDecimal totalInvestimento,
                        BigDecimal total, BigDecimal custeio12Meses, BigDecimal mediaMensal, BigDecimal custoM2Ano,
                        String periodo12Meses) {
    }

    public record LinhaPainel(Long imovelId, String nome, String sigla, Long regionalId, Long tipoImovelId,
                              Ocupacao ocupacao,
                              String municipio, BigDecimal areaConstruida, BigDecimal custeio, BigDecimal investimento,
                              BigDecimal total, BigDecimal custoM2, BigDecimal investimentoAcumulado,
                              Map<Grupo, BigDecimal> porGrupo, long avisos, long vencidos) {
    }

    public enum Gravidade { VENCIDO, ATENCAO }

    /** Aviso de um imóvel. aba: onde resolver na tela do imóvel. */
    public record Alerta(Long imovelId, String imovel, Gravidade gravidade, String mensagem, LocalDate data, String aba) {
    }

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final String[] MESES = {"jan", "fev", "mar", "abr", "mai", "jun", "jul", "ago", "set", "out", "nov", "dez"};
    private static final BigDecimal CEM = BigDecimal.valueOf(100);

    private final ImovelRepository imoveis;
    private final ContratoImovelRepository contratosImovel;
    private final ObraImovelRepository obrasImovel;
    private final VistoriaRepository vistorias;
    private final DocumentoImovelRepository documentos;
    private final ServicoRepository servicos;
    private final FaturaRepository faturas;
    private final GastoRepository gastos;
    private final ApoioImoveisService apoio;
    private final ContratosParaImoveis contratos;
    private final ObrasParaImoveis obras;
    private final RegrasDoSistema regras;

    CustoImovelService(ImovelRepository imoveis, ContratoImovelRepository contratosImovel,
                       ObraImovelRepository obrasImovel, VistoriaRepository vistorias,
                       DocumentoImovelRepository documentos, ServicoRepository servicos, FaturaRepository faturas,
                       GastoRepository gastos, ApoioImoveisService apoio, ContratosParaImoveis contratos,
                       ObrasParaImoveis obras, RegrasDoSistema regras) {
        this.regras = regras;
        this.imoveis = imoveis;
        this.contratosImovel = contratosImovel;
        this.obrasImovel = obrasImovel;
        this.vistorias = vistorias;
        this.documentos = documentos;
        this.servicos = servicos;
        this.faturas = faturas;
        this.gastos = gastos;
        this.apoio = apoio;
        this.contratos = contratos;
        this.obras = obras;
    }

    // ---------- Lançamentos ----------

    /** Tudo o que entra no custo dos imóveis informados. */
    public List<Lancamento> lancamentos(Collection<Long> imovelIds) {
        Set<Long> ids = new HashSet<>(imovelIds);
        Map<Long, ItemApoioImovel> apoioPorId = apoio.todos().stream()
                .collect(Collectors.toMap(ItemApoioImovel::getId, Function.identity()));
        List<Lancamento> l = new ArrayList<>();

        List<Servico> contas = servicos.findAll().stream().filter(s -> ids.contains(s.getImovelId())).toList();
        Map<Long, Servico> contaPorId = contas.stream().collect(Collectors.toMap(Servico::getId, Function.identity()));
        for (Fatura f : contas.isEmpty() ? List.<Fatura>of()
                : faturas.findByServicoIdInOrderByAnoDescMesDesc(contaPorId.keySet())) {
            Servico s = contaPorId.get(f.getServicoId());
            l.add(new Lancamento(s.getImovelId(), f.getAno(), f.getMes(), Grupo.CONTAS,
                    descricao(apoioPorId, s.getTipoServicoId()), f.getValor()));
        }

        // contrato que é pago por fatura (ex.: telefonia) não conta duas vezes
        Set<String> pagosPorFatura = contas.stream().filter(s -> s.getContratoId() != null)
                .map(s -> s.getImovelId() + ":" + s.getContratoId()).collect(Collectors.toSet());
        List<ContratoImovel> vinculos = contratosImovel.findByImovelIdIn(ids).stream()
                .filter(v -> !pagosPorFatura.contains(v.getImovelId() + ":" + v.getContratoId())).toList();
        List<ObraImovel> obrasDosImoveis = obrasImovel.findByImovelIdIn(ids);
        Map<Long, ObrasParaImoveis.Obra> obraPorId = obras.obras(obrasDosImoveis.stream().map(ObraImovel::getObraId)
                .toList()).stream().collect(Collectors.toMap(ObrasParaImoveis.Obra::id, Function.identity()));

        Set<Long> contratoIds = new HashSet<>();
        vinculos.forEach(v -> contratoIds.add(v.getContratoId()));
        obraPorId.values().forEach(o -> contratoIds.add(o.contratoId()));
        Map<Long, List<PagamentoMes>> pagos = contratos.pagamentos(contratoIds).stream()
                .collect(Collectors.groupingBy(PagamentoMes::contratoId));

        for (ContratoImovel v : vinculos) {
            ItemApoioImovel tipo = apoioPorId.get(v.getTipoContratoId());
            Grupo g = tipo != null && "LOCACAO".equals(tipo.getCodigo()) ? Grupo.LOCACAO : Grupo.CONTRATOS;
            for (PagamentoMes p : pagos.getOrDefault(v.getContratoId(), List.of())) {
                BigDecimal parte = p.valor().multiply(v.getPercentualRateio()).divide(CEM, 2, RoundingMode.HALF_EVEN);
                l.add(new Lancamento(v.getImovelId(), p.ano(), p.mes(), g, tipo == null ? "Contrato" : tipo.getDescricao(), parte));
            }
        }
        for (ObraImovel oi : obrasDosImoveis) {
            ObrasParaImoveis.Obra o = obraPorId.get(oi.getObraId());
            if (o == null) {
                continue;
            }
            for (PagamentoMes p : pagos.getOrDefault(o.contratoId(), List.of())) {
                l.add(new Lancamento(oi.getImovelId(), p.ano(), p.mes(), Grupo.OBRAS, o.nome(), p.valor()));
            }
        }
        for (Gasto g : gastos.findAllByOrderByDataGastoDesc()) {
            if (ids.contains(g.getImovelId())) {
                l.add(new Lancamento(g.getImovelId(), g.getDataGasto().getYear(), g.getDataGasto().getMonthValue(),
                        Grupo.GASTOS, descricao(apoioPorId, g.getCategoriaId()), g.getValor()));
            }
        }
        return l;
    }

    private static String descricao(Map<Long, ItemApoioImovel> apoio, Long id) {
        ItemApoioImovel i = apoio.get(id);
        return i == null ? "—" : i.getDescricao();
    }

    // ---------- Custo de uma Unidade ----------

    public Custo custo(Imovel imovel) {
        return custo(imovel, lancamentos(List.of(imovel.getId())), LocalDate.now());
    }

    static Custo custo(Imovel imovel, List<Lancamento> lancamentos, LocalDate hoje) {
        Map<Integer, List<Lancamento>> porAno = new TreeMap<>(Comparator.reverseOrder());
        lancamentos.forEach(x -> porAno.computeIfAbsent(x.ano(), k -> new ArrayList<>()).add(x));
        List<Ano> anos = porAno.entrySet().stream().map(e -> ano(e.getKey(), e.getValue())).toList();

        Map<String, Detalhe> detalhes = new LinkedHashMap<>();
        lancamentos.stream().sorted(Comparator.comparing(Lancamento::grupo).thenComparing(Lancamento::descricao))
                .forEach(x -> detalhes.merge(x.grupo() + "|" + x.descricao(), new Detalhe(x.grupo(), x.descricao(), x.valor()),
                        (a, b) -> new Detalhe(a.grupo(), a.descricao(), a.valor().add(b.valor()))));

        BigDecimal custeio = soma(lancamentos.stream().filter(x -> x.grupo().custeio()).toList());
        BigDecimal investimento = soma(lancamentos.stream().filter(x -> !x.grupo().custeio()).toList());

        // últimos 12 meses completos
        YearMonth fim = YearMonth.from(hoje).minusMonths(1);
        YearMonth inicio = fim.minusMonths(11);
        BigDecimal custeio12 = soma(lancamentos.stream().filter(x -> x.grupo().custeio())
                .filter(x -> !YearMonth.of(x.ano(), x.mes()).isBefore(inicio) && !YearMonth.of(x.ano(), x.mes()).isAfter(fim))
                .toList());
        BigDecimal area = imovel.getAreaConstruida();
        BigDecimal m2 = area == null || area.signum() == 0 ? null : custeio12.divide(area, 2, RoundingMode.HALF_EVEN);
        return new Custo(anos, List.copyOf(detalhes.values()), custeio, investimento, custeio.add(investimento), custeio12,
                custeio12.divide(BigDecimal.valueOf(12), 2, RoundingMode.HALF_EVEN), m2,
                MESES[inicio.getMonthValue() - 1] + "/" + inicio.getYear() + " a " + MESES[fim.getMonthValue() - 1] + "/" + fim.getYear());
    }

    private static Ano ano(int ano, List<Lancamento> l) {
        Map<Grupo, BigDecimal> porGrupo = new EnumMap<>(Grupo.class);
        for (Grupo g : Grupo.values()) {
            porGrupo.put(g, soma(l.stream().filter(x -> x.grupo() == g).toList()));
        }
        BigDecimal custeio = soma(l.stream().filter(x -> x.grupo().custeio()).toList());
        BigDecimal investimento = soma(l.stream().filter(x -> !x.grupo().custeio()).toList());
        return new Ano(ano, porGrupo, custeio, investimento, custeio.add(investimento));
    }

    private static BigDecimal soma(List<Lancamento> l) {
        return l.stream().map(Lancamento::valor).reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_EVEN);
    }

    // ---------- Painel de todas as Unidades ----------

    public List<LinhaPainel> painel(int ano, Long regionalId, boolean incluirInativos) {
        List<Imovel> lista = imoveis.findAllByOrderByNome().stream()
                .filter(i -> incluirInativos || i.isAtivo())
                .filter(i -> regionalId == null || regionalId.equals(i.getRegionalId())).toList();
        Map<Long, List<Lancamento>> porImovel = lancamentos(lista.stream().map(Imovel::getId).toList()).stream()
                .collect(Collectors.groupingBy(Lancamento::imovelId));
        Map<Long, List<Alerta>> avisos = alertas(lista, LocalDate.now()).stream()
                .collect(Collectors.groupingBy(Alerta::imovelId));
        return lista.stream().map(i -> {
            List<Lancamento> todos = porImovel.getOrDefault(i.getId(), List.of());
            Ano a = ano(ano, todos.stream().filter(x -> x.ano() == ano).toList());
            BigDecimal area = i.getAreaConstruida();
            BigDecimal m2 = area == null || area.signum() == 0 ? null : a.custeio().divide(area, 2, RoundingMode.HALF_EVEN);
            List<Alerta> al = avisos.getOrDefault(i.getId(), List.of());
            return new LinhaPainel(i.getId(), i.getNome(), i.getSigla(), i.getRegionalId(), i.getTipoImovelId(),
                    i.getOcupacao(),
                    i.getMunicipio(), area, a.custeio(), a.investimento(), a.total(), m2,
                    soma(todos.stream().filter(x -> !x.grupo().custeio()).toList()), a.porGrupo(), al.size(),
                    al.stream().filter(x -> x.gravidade() == Gravidade.VENCIDO).count());
        }).toList();
    }

    // ---------- Avisos ----------

    public List<Alerta> alertas(Long regionalId) {
        return alertas(imoveis.findAllByOrderByNome().stream().filter(Imovel::isAtivo)
                .filter(i -> regionalId == null || regionalId.equals(i.getRegionalId())).toList(), LocalDate.now());
    }

    public List<Alerta> alertasDo(Imovel imovel) {
        return alertas(List.of(imovel), LocalDate.now());
    }

    /** Último dia que ainda gera aviso hoje, pela antecedência que a regra manda. */
    public LocalDate limite(RegraSistema regra, LocalDate hoje) {
        return hoje.plusDays(regras.inteiro(regra, hoje));
    }

    private List<Alerta> alertas(List<Imovel> lista, LocalDate hoje) {
        List<Imovel> ativos = lista.stream().filter(Imovel::isAtivo).toList();
        if (ativos.isEmpty()) {
            return List.of();
        }
        Set<Long> ids = ativos.stream().map(Imovel::getId).collect(Collectors.toSet());
        Map<Long, ItemApoioImovel> apoioPorId = apoio.todos().stream()
                .collect(Collectors.toMap(ItemApoioImovel::getId, Function.identity()));
        List<Alerta> r = new ArrayList<>();
        LocalDate limiteDocumento = limite(RegraSistema.IMOVEL_AVISO_DOCUMENTO, hoje);
        LocalDate limiteCessao = limite(RegraSistema.IMOVEL_AVISO_CESSAO, hoje);
        LocalDate limiteContrato = limite(RegraSistema.IMOVEL_AVISO_CONTRATO, hoje);
        LocalDate limiteReajuste = limite(RegraSistema.IMOVEL_AVISO_REAJUSTE, hoje);
        LocalDate limiteVistoria = limite(RegraSistema.IMOVEL_AVISO_VISTORIA, hoje);

        List<ContratoImovel> vinculos = contratosImovel.findByImovelIdIn(ids);
        Map<Long, Contrato> contratoPorId = contratos.contratos(vinculos.stream().map(ContratoImovel::getContratoId)
                .collect(Collectors.toSet())).stream().collect(Collectors.toMap(Contrato::id, Function.identity()));
        Map<Long, Reajuste> reajustes = contratos.reajustes(contratoPorId.keySet()).stream()
                .collect(Collectors.toMap(Reajuste::contratoId, Function.identity()));
        List<Servico> contas = servicos.findAll().stream().filter(s -> s.isAtivo() && ids.contains(s.getImovelId())).toList();
        YearMonth anterior = YearMonth.from(hoje).minusMonths(1);
        Set<Long> comFaturaAnterior = contas.isEmpty() ? Set.of() : faturas.findByServicoIdInOrderByAnoDescMesDesc(
                        contas.stream().map(Servico::getId).toList()).stream()
                .filter(f -> f.getAno() == anterior.getYear() && f.getMes() == anterior.getMonthValue())
                .map(Fatura::getServicoId).collect(Collectors.toSet());
        Map<Long, Vistoria> ultimaVistoria = new LinkedHashMap<>();
        vistorias.findAllByOrderByDataVistoriaDescIdDesc().forEach(v -> ultimaVistoria.putIfAbsent(v.getImovelId(), v));

        for (Imovel i : ativos) {
            // Documentos: vale o mais recente de cada tipo
            Map<Long, Documento> ultimoPorTipo = new LinkedHashMap<>();
            documentos.findByImovelIdOrderByDataEmissaoDescIdDesc(i.getId())
                    .forEach(d -> ultimoPorTipo.putIfAbsent(d.getTipoDocumentoId(), d));
            for (Documento d : ultimoPorTipo.values()) {
                if (d.getDataValidade() == null) {
                    continue;
                }
                String nome = curto(descricao(apoioPorId, d.getTipoDocumentoId()));
                if (d.getDataValidade().isBefore(hoje)) {
                    r.add(new Alerta(i.getId(), i.getNome(), Gravidade.VENCIDO,
                            nome + " vencido em " + DATA.format(d.getDataValidade()), d.getDataValidade(), "documentos"));
                } else if (!d.getDataValidade().isAfter(limiteDocumento)) {
                    r.add(new Alerta(i.getId(), i.getNome(), Gravidade.ATENCAO,
                            nome + " vence em " + DATA.format(d.getDataValidade()), d.getDataValidade(), "documentos"));
                }
            }
            boolean temBombeiros = ultimoPorTipo.keySet().stream().map(apoioPorId::get).filter(Objects::nonNull)
                    .anyMatch(t -> "AVCB".equals(t.getCodigo()) || "CLCB".equals(t.getCodigo()));
            if (!temBombeiros) {
                r.add(new Alerta(i.getId(), i.getNome(), Gravidade.ATENCAO, "Sem AVCB ou CLCB cadastrado", null, "documentos"));
            }

            Vistoria v = ultimaVistoria.get(i.getId());
            if (v != null && v.getProximaVistoria() != null) {
                if (v.getProximaVistoria().isBefore(hoje)) {
                    r.add(new Alerta(i.getId(), i.getNome(), Gravidade.VENCIDO,
                            "Vistoria atrasada (prevista para " + DATA.format(v.getProximaVistoria()) + ")",
                            v.getProximaVistoria(), "vistorias"));
                } else if (!v.getProximaVistoria().isAfter(limiteVistoria)) {
                    r.add(new Alerta(i.getId(), i.getNome(), Gravidade.ATENCAO,
                            "Vistoria prevista para " + DATA.format(v.getProximaVistoria()), v.getProximaVistoria(), "vistorias"));
                }
            }
            if (v != null && v.getResultado() == Vistoria.Resultado.COM_PENDENCIAS) {
                r.add(new Alerta(i.getId(), i.getNome(), Gravidade.ATENCAO,
                        "Última vistoria (" + DATA.format(v.getDataVistoria()) + ") com pendências", v.getDataVistoria(), "vistorias"));
            }

            if (i.getOcupacao() == Ocupacao.CEDIDO && i.getCessaoFim() != null) {
                if (i.getCessaoFim().isBefore(hoje)) {
                    r.add(new Alerta(i.getId(), i.getNome(), Gravidade.VENCIDO,
                            "Cessão de uso vencida em " + DATA.format(i.getCessaoFim()), i.getCessaoFim(), "imovel"));
                } else if (!i.getCessaoFim().isAfter(limiteCessao)) {
                    r.add(new Alerta(i.getId(), i.getNome(), Gravidade.ATENCAO,
                            "Cessão de uso vence em " + DATA.format(i.getCessaoFim()), i.getCessaoFim(), "imovel"));
                }
            }

            List<ContratoImovel> doImovel = vinculos.stream().filter(x -> x.getImovelId().equals(i.getId())).toList();
            if (i.getOcupacao() == Ocupacao.ALUGADO && doImovel.stream().map(x -> apoioPorId.get(x.getTipoContratoId()))
                    .noneMatch(t -> t != null && "LOCACAO".equals(t.getCodigo()))) {
                r.add(new Alerta(i.getId(), i.getNome(), Gravidade.ATENCAO,
                        "Imóvel alugado sem contrato de locação ligado", null, "contratos"));
            }
            for (ContratoImovel x : doImovel) {
                Contrato c = contratoPorId.get(x.getContratoId());
                if (c == null || !vigente(c.situacao())) {
                    continue;
                }
                LocalDate fimContrato = c.dataFinalAtual() != null ? c.dataFinalAtual() : c.dataFinal();
                String nome = "Contrato " + c.numeroAno() + " (" + descricao(apoioPorId, x.getTipoContratoId()).toLowerCase() + ")";
                if (fimContrato != null && fimContrato.isBefore(hoje)) {
                    r.add(new Alerta(i.getId(), i.getNome(), Gravidade.VENCIDO,
                            nome + " venceu em " + DATA.format(fimContrato), fimContrato, "contratos"));
                } else if (fimContrato != null && !fimContrato.isAfter(limiteContrato)) {
                    r.add(new Alerta(i.getId(), i.getNome(), Gravidade.ATENCAO,
                            nome + " vence em " + DATA.format(fimContrato), fimContrato, "contratos"));
                }
                LocalDate proximo = proximoReajuste(reajustes.get(c.id()));
                if (proximo != null && !proximo.isAfter(limiteReajuste)) {
                    r.add(new Alerta(i.getId(), i.getNome(), Gravidade.ATENCAO, (proximo.isAfter(hoje)
                            ? "Reajuste anual do " + nome.substring(0, 1).toLowerCase() + nome.substring(1) + " em "
                            : "Reajuste anual do " + nome.substring(0, 1).toLowerCase() + nome.substring(1) + " previsto desde ")
                            + DATA.format(proximo), proximo, "contratos"));
                }
            }

            for (Servico s : contas) {
                if (!s.getImovelId().equals(i.getId()) || comFaturaAnterior.contains(s.getId())) {
                    continue;
                }
                LocalDate criada = s.getCriadoEm() == null ? hoje : s.getCriadoEm().atZone(ZoneId.of("America/Sao_Paulo")).toLocalDate();
                if (criada.isBefore(anterior.plusMonths(1).atDay(1))) {
                    r.add(new Alerta(i.getId(), i.getNome(), Gravidade.ATENCAO, "Falta a fatura de "
                            + MESES[anterior.getMonthValue() - 1] + "/" + anterior.getYear() + ": "
                            + descricao(apoioPorId, s.getTipoServicoId()).toLowerCase() + " (" + s.getFornecedor() + ")",
                            null, "contas"));
                }
            }
        }
        r.sort(Comparator.comparing(Alerta::gravidade).thenComparing(Alerta::data, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(Alerta::imovel));
        return r;
    }

    /** Próximo reajuste anual: 12 meses depois da data-base (início do contrato ou último reajuste). */
    public static LocalDate proximoReajuste(Reajuste r) {
        return r == null || !r.comReajuste() || r.dataBase() == null ? null : r.dataBase().plusYears(1);
    }

    static boolean vigente(String situacao) {
        return "EM_EXECUCAO".equals(situacao) || "AGUARDANDO_ORDEM_SERVICO".equals(situacao);
    }

    /** "AVCB (Auto de Vistoria...)" vira "AVCB" nos avisos. */
    private static String curto(String descricao) {
        int p = descricao.indexOf(" (");
        return p > 0 ? descricao.substring(0, p) : descricao;
    }
}
