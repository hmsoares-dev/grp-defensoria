package br.gov.sp.defensoria.grp.frota.api;

import br.gov.sp.defensoria.grp.comum.Versao;
import br.gov.sp.defensoria.grp.frota.aplicacao.AtestadoDocx;
import br.gov.sp.defensoria.grp.frota.aplicacao.AtestadoService;
import br.gov.sp.defensoria.grp.frota.aplicacao.AtestadoService.Dados;
import br.gov.sp.defensoria.grp.frota.aplicacao.AtestadoService.Filtro;
import br.gov.sp.defensoria.grp.frota.aplicacao.CadastrosFrotaService;
import br.gov.sp.defensoria.grp.frota.dominio.Abastecimento;
import br.gov.sp.defensoria.grp.frota.dominio.Atestado;
import br.gov.sp.defensoria.grp.frota.dominio.Corrida;
import br.gov.sp.defensoria.grp.frota.dominio.Empresa;
import br.gov.sp.defensoria.grp.frota.dominio.TipoAtestado;
import br.gov.sp.defensoria.grp.frota.dominio.Unidade;
import br.gov.sp.defensoria.grp.frota.dominio.Veiculo;
import br.gov.sp.defensoria.grp.frota.dominio.VeiculoAtestado;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Atestados de utilização dos serviços de transporte, preenchidos pelas Unidades. */
@RestController
@RequestMapping("/api/v1/frota/atestados")
@Transactional
class AtestadoController {

    private final AtestadoService atestados;
    private final CadastrosFrotaService cadastros;

    AtestadoController(AtestadoService atestados, CadastrosFrotaService cadastros) {
        this.atestados = atestados;
        this.cadastros = cadastros;
    }

    record ResumoDto(Long id, TipoAtestado tipo, String tipoTitulo, Long unidadeId, String unidade, int ano, int mes,
                     int quinzena, String referencia, LocalDate prazo, Atestado.Situacao situacao,
                     boolean houveUtilizacao, int itens, BigDecimal valor, boolean atrasado, Instant enviadoEm,
                     String devolucaoMotivo) {
    }

    record VeiculoItemDto(Long id, Long veiculoId, String placa, String marcaModelo, Integer kmInicial,
                          Integer kmFinal, Integer kmRodado, BigDecimal valorMensal, String observacao) {
    }

    record CorridaDto(Long id, LocalDate data, String numeroChamado, String solicitante, String passageiro,
                      String origem, String destino, String justificativa, BigDecimal km, BigDecimal valor) {
    }

    record AbastecimentoDto(Long id, LocalDate data, String cupom, Long veiculoId, String placa, String posto,
                            Integer hodometro, Abastecimento.Combustivel combustivel, BigDecimal litros,
                            BigDecimal valor) {
    }

    record AtestadoDto(ResumoDto resumo, Long empresaId, String empresa, LocalDate periodoInicio,
                       LocalDate periodoFim, Atestado.Avaliacao avaliacao, String ocorrencias,
                       String responsavelNome, String responsavelCargo, String enviadoPor,
                       List<VeiculoItemDto> veiculos, List<CorridaDto> corridas,
                       List<AbastecimentoDto> abastecimentos, String criadoPor, Instant criadoEm, Versao versao) {
    }

    record NovoAtestado(TipoAtestado tipo, Long unidadeId, Integer ano, Integer mes, Integer quinzena) {
    }

    record Devolucao(String motivo) {
    }

    static BigDecimal valor(Atestado a) {
        return switch (a.getTipo()) {
            case LOCACAO -> soma(a.getVeiculos().stream().map(VeiculoAtestado::getValorMensal));
            case APLICATIVO -> soma(a.getCorridas().stream().map(Corrida::getValor));
            case COMBUSTIVEL -> soma(a.getAbastecimentos().stream().map(Abastecimento::getValor));
        };
    }

    private static BigDecimal soma(java.util.stream.Stream<BigDecimal> s) {
        return s.filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private ResumoDto resumo(Atestado a, Map<Long, Unidade> unidades) {
        int itens = a.getVeiculos().size() + a.getCorridas().size() + a.getAbastecimentos().size();
        boolean atrasado = a.getSituacao() == Atestado.Situacao.RASCUNHO
                ? LocalDate.now(AtestadoService.FUSO).isAfter(a.getPrazo()) : a.enviadoComAtraso();
        Unidade u = unidades.get(a.getUnidadeId());
        return new ResumoDto(a.getId(), a.getTipo(), a.getTipo().titulo(), a.getUnidadeId(),
                u == null ? null : u.getNome(), a.getAno(), a.getMes(), a.getQuinzena(), a.competencia().descricao(),
                a.getPrazo(), a.getSituacao(), a.isHouveUtilizacao(), itens, valor(a), atrasado, a.getEnviadoEm(),
                a.getDevolucaoMotivo());
    }

    private Map<Long, Unidade> unidades() {
        return cadastros.unidades().stream().collect(Collectors.toMap(Unidade::getId, Function.identity()));
    }

    private Map<Long, Veiculo> veiculos() {
        return cadastros.veiculos().stream().collect(Collectors.toMap(Veiculo::getId, Function.identity()));
    }

    private AtestadoDto dto(Atestado a) {
        Map<Long, Veiculo> v = veiculos();
        Empresa e = a.getEmpresaId() == null ? null : cadastros.empresa(a.getEmpresaId());
        return new AtestadoDto(resumo(a, unidades()), a.getEmpresaId(), e == null ? null : e.getNome(),
                a.getPeriodoInicio(), a.getPeriodoFim(), a.getAvaliacao(), a.getOcorrencias(), a.getResponsavelNome(),
                a.getResponsavelCargo(), a.getEnviadoPor(),
                a.getVeiculos().stream().map(i -> {
                    Veiculo x = v.get(i.getVeiculoId());
                    return new VeiculoItemDto(i.getId(), i.getVeiculoId(), x.getPlaca(), x.getMarcaModelo(),
                            i.getKmInicial(), i.getKmFinal(), i.kmRodado(), i.getValorMensal(), i.getObservacao());
                }).toList(),
                a.getCorridas().stream().map(c -> new CorridaDto(c.getId(), c.getData(), c.getNumeroChamado(),
                        c.getSolicitante(), c.getPassageiro(), c.getOrigem(), c.getDestino(), c.getJustificativa(),
                        c.getKm(), c.getValor())).toList(),
                a.getAbastecimentos().stream().map(b -> new AbastecimentoDto(b.getId(), b.getData(), b.getCupom(),
                        b.getVeiculoId(), v.get(b.getVeiculoId()).getPlaca(), b.getPosto(), b.getHodometro(),
                        b.getCombustivel(), b.getLitros(), b.getValor())).toList(),
                a.getCriadoPor(), a.getCriadoEm(), Versao.de(a));
    }

    @GetMapping
    @Transactional(readOnly = true)
    List<ResumoDto> listar(@RequestParam(required = false) Integer ano, @RequestParam(required = false) Integer mes,
                           @RequestParam(required = false) TipoAtestado tipo,
                           @RequestParam(required = false) Long unidadeId,
                           @RequestParam(required = false) Atestado.Situacao situacao) {
        Map<Long, Unidade> u = unidades();
        return atestados.listar(new Filtro(ano, mes, tipo, unidadeId, situacao)).stream()
                .map(a -> resumo(a, u))
                .sorted((x, y) -> {
                    int c = Integer.compare(y.mes(), x.mes());
                    if (c == 0) {
                        c = Integer.compare(y.quinzena(), x.quinzena());
                    }
                    return c != 0 ? c : String.valueOf(x.unidade()).compareTo(String.valueOf(y.unidade()));
                })
                .toList();
    }

    @GetMapping("/{id:\\d+}")
    @Transactional(readOnly = true)
    AtestadoDto consultar(@PathVariable Long id) {
        return dto(atestados.atestado(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    AtestadoDto criar(@RequestBody NovoAtestado r) {
        return dto(atestados.criar(r.tipo(), r.unidadeId(), r.ano(), r.mes(), r.quinzena()));
    }

    @PutMapping("/{id:\\d+}")
    AtestadoDto salvar(@PathVariable Long id, @RequestBody Dados d) {
        return dto(atestados.salvar(id, d));
    }

    @PostMapping("/{id:\\d+}/envio")
    AtestadoDto enviar(@PathVariable Long id, Principal quem) {
        return dto(atestados.enviar(id, quem == null ? "local" : quem.getName()));
    }

    @PostMapping("/{id:\\d+}/devolucao")
    AtestadoDto devolver(@PathVariable Long id, @RequestBody Devolucao d) {
        return dto(atestados.devolver(id, d.motivo()));
    }

    @DeleteMapping("/{id:\\d+}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluir(@PathVariable Long id) {
        atestados.excluir(id);
    }

    @GetMapping("/{id:\\d+}/documento")
    @Transactional(readOnly = true)
    ResponseEntity<byte[]> documento(@PathVariable Long id) {
        Atestado a = atestados.atestado(id);
        Unidade u = cadastros.unidade(a.getUnidadeId());
        Empresa e = a.getEmpresaId() == null ? null : cadastros.empresa(a.getEmpresaId());
        byte[] arquivo = AtestadoDocx.gerar(a, u, e, veiculos());
        String nome = "atestado-" + a.getTipo().name().toLowerCase() + "-" + (u.getSigla() == null ? u.getId() : u.getSigla())
                + "-" + a.getAno() + "-" + String.format("%02d", a.getMes())
                + (a.getQuinzena() == 0 ? "" : "-q" + a.getQuinzena()) + ".docx";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(nome, StandardCharsets.UTF_8).build().toString())
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                .body(arquivo);
    }
}
