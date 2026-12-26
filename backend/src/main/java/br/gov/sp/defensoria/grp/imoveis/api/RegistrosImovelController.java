package br.gov.sp.defensoria.grp.imoveis.api;

import br.gov.sp.defensoria.grp.comum.Versao;
import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.contratos.ContratosParaImoveis;
import br.gov.sp.defensoria.grp.contratos.ContratosParaObras.Contrato;
import br.gov.sp.defensoria.grp.imoveis.aplicacao.ApoioImoveisService;
import br.gov.sp.defensoria.grp.imoveis.aplicacao.CustoImovelService;
import br.gov.sp.defensoria.grp.imoveis.aplicacao.ImoveisService;
import br.gov.sp.defensoria.grp.imoveis.dominio.Documento;
import br.gov.sp.defensoria.grp.imoveis.dominio.Fatura;
import br.gov.sp.defensoria.grp.imoveis.dominio.Gasto;
import br.gov.sp.defensoria.grp.imoveis.dominio.ItemApoioImovel;
import br.gov.sp.defensoria.grp.imoveis.dominio.Servico;
import br.gov.sp.defensoria.grp.imoveis.dominio.Vistoria;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** O que se registra em cada imóvel: vistorias, documentos (AVCB, alvarás), contas de consumo e faturas, gastos. */
@RestController
@RequestMapping("/api/v1/imoveis/{imovel:\\d+}")
@Transactional
class RegistrosImovelController {

    record VistoriaDto(Long id, LocalDate dataVistoria, Vistoria.Tipo tipo, String responsavel,
                       Vistoria.Resultado resultado, String descricao, String pendencias, LocalDate proximaVistoria,
                       String criadoPor, Versao versao) {
        static VistoriaDto de(Vistoria v) {
            return new VistoriaDto(v.getId(), v.getDataVistoria(), v.getTipo(), v.getResponsavel(), v.getResultado(),
                    v.getDescricao(), v.getPendencias(), v.getProximaVistoria(), v.getCriadoPor(), Versao.de(v));
        }
    }

    /** situacao: SEM_VALIDADE, VIGENTE, VENCE_EM_BREVE (no prazo de aviso), VENCIDO; substituido = há um mais novo do mesmo tipo. */
    record DocumentoDto(Long id, Long tipoDocumentoId, String tipoDocumento, String numero, String orgaoEmissor,
                        LocalDate dataEmissao, LocalDate dataValidade, String observacao, String situacao,
                        boolean substituido, Versao versao) {
    }

    record FaturaDto(Long id, int ano, int mes, LocalDate vencimento, BigDecimal valor, BigDecimal consumo,
                     String numeroDocumento, LocalDate dataPagamento, String observacao, Versao versao) {
        static FaturaDto de(Fatura f) {
            return new FaturaDto(f.getId(), f.getAno(), f.getMes(), f.getVencimento(), f.getValor(), f.getConsumo(),
                    f.getNumeroDocumento(), f.getDataPagamento(), f.getObservacao(), Versao.de(f));
        }
    }

    record ContaDto(Long id, Long tipoServicoId, String tipoServico, String unidadeConsumo, String fornecedor,
                    String identificador, Long contratoId, String contrato, Short diaVencimento, boolean ativo,
                    String observacao, List<FaturaDto> faturas, Versao versao) {
    }

    record GastoDto(Long id, Long categoriaId, String categoria, LocalDate dataGasto, String descricao,
                    BigDecimal valor, String fornecedor, String documento, String processo, Long contratoId,
                    String contrato, String observacao, Versao versao) {
    }

    private final ImoveisService servico;
    private final ApoioImoveisService apoio;
    private final ContratosParaImoveis contratos;
    private final CustoImovelService custos;

    RegistrosImovelController(ImoveisService servico, ApoioImoveisService apoio, ContratosParaImoveis contratos,
                             CustoImovelService custos) {
        this.custos = custos;
        this.servico = servico;
        this.apoio = apoio;
        this.contratos = contratos;
    }

    private Map<Long, ItemApoioImovel> apoio() {
        return apoio.todos().stream().collect(Collectors.toMap(ItemApoioImovel::getId, Function.identity()));
    }

    private Map<Long, String> contratos(Set<Long> ids) {
        ids.remove(null);
        return contratos.contratos(ids).stream().collect(Collectors.toMap(Contrato::id, Contrato::numeroAno));
    }

    // ---------- Vistorias ----------

    @GetMapping("/vistorias")
    @Transactional(readOnly = true)
    List<VistoriaDto> vistorias(@PathVariable Long imovel) {
        servico.imovel(imovel);
        return servico.vistoriasDo(imovel).stream().map(VistoriaDto::de).toList();
    }

    @PostMapping("/vistorias")
    @ResponseStatus(HttpStatus.CREATED)
    VistoriaDto incluirVistoria(@PathVariable Long imovel, @RequestBody Vistoria.Dados d) {
        return VistoriaDto.de(servico.salvarVistoria(imovel, null, d));
    }

    @PutMapping("/vistorias/{id:\\d+}")
    VistoriaDto alterarVistoria(@PathVariable Long imovel, @PathVariable Long id, @RequestBody Vistoria.Dados d) {
        return VistoriaDto.de(servico.salvarVistoria(imovel, id, d));
    }

    @DeleteMapping("/vistorias/{id:\\d+}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluirVistoria(@PathVariable Long imovel, @PathVariable Long id) {
        servico.excluirVistoria(imovel, id);
    }

    // ---------- Documentos ----------

    @GetMapping("/documentos")
    @Transactional(readOnly = true)
    List<DocumentoDto> documentos(@PathVariable Long imovel) {
        servico.imovel(imovel);
        Map<Long, ItemApoioImovel> a = apoio();
        LocalDate hoje = LocalDate.now();
        LocalDate limite = custos.limite(RegraSistema.IMOVEL_AVISO_DOCUMENTO, hoje);
        Set<Long> vistos = new HashSet<>();
        return servico.documentosDo(imovel).stream().map(d -> {
            boolean substituido = !vistos.add(d.getTipoDocumentoId());
            ItemApoioImovel t = a.get(d.getTipoDocumentoId());
            return new DocumentoDto(d.getId(), d.getTipoDocumentoId(), t == null ? null : t.getDescricao(), d.getNumero(),
                    d.getOrgaoEmissor(), d.getDataEmissao(), d.getDataValidade(), d.getObservacao(),
                    situacao(d.getDataValidade(), hoje, limite), substituido, Versao.de(d));
        }).toList();
    }

    static String situacao(LocalDate validade, LocalDate hoje, LocalDate limite) {
        if (validade == null) {
            return "SEM_VALIDADE";
        }
        if (validade.isBefore(hoje)) {
            return "VENCIDO";
        }
        return validade.isAfter(limite) ? "VIGENTE" : "VENCE_EM_BREVE";
    }

    @PostMapping("/documentos")
    @ResponseStatus(HttpStatus.CREATED)
    Map<String, Long> incluirDocumento(@PathVariable Long imovel, @RequestBody Documento.Dados d) {
        return Map.of("id", servico.salvarDocumento(imovel, null, d).getId());
    }

    @PutMapping("/documentos/{id:\\d+}")
    Map<String, Long> alterarDocumento(@PathVariable Long imovel, @PathVariable Long id, @RequestBody Documento.Dados d) {
        return Map.of("id", servico.salvarDocumento(imovel, id, d).getId());
    }

    @DeleteMapping("/documentos/{id:\\d+}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluirDocumento(@PathVariable Long imovel, @PathVariable Long id) {
        servico.excluirDocumento(imovel, id);
    }

    // ---------- Contas de consumo e faturas ----------

    @GetMapping("/contas")
    @Transactional(readOnly = true)
    List<ContaDto> contas(@PathVariable Long imovel) {
        servico.imovel(imovel);
        List<Servico> lista = servico.servicosDo(imovel);
        Map<Long, List<Fatura>> faturas = servico.faturasDe(lista.stream().map(Servico::getId).toList()).stream()
                .collect(Collectors.groupingBy(Fatura::getServicoId));
        Map<Long, ItemApoioImovel> a = apoio();
        Map<Long, String> c = contratos(lista.stream().map(Servico::getContratoId).collect(Collectors.toSet()));
        return lista.stream().map(s -> {
            ItemApoioImovel t = a.get(s.getTipoServicoId());
            return new ContaDto(s.getId(), s.getTipoServicoId(), t == null ? null : t.getDescricao(),
                    t == null ? null : t.getUnidadeMedida(), s.getFornecedor(), s.getIdentificador(), s.getContratoId(),
                    c.get(s.getContratoId()), s.getDiaVencimento(), s.isAtivo(), s.getObservacao(),
                    faturas.getOrDefault(s.getId(), List.of()).stream().map(FaturaDto::de).toList(), Versao.de(s));
        }).toList();
    }

    @PostMapping("/contas")
    @ResponseStatus(HttpStatus.CREATED)
    Map<String, Long> incluirConta(@PathVariable Long imovel, @RequestBody Servico.Dados d) {
        return Map.of("id", servico.salvarServico(imovel, null, d).getId());
    }

    @PutMapping("/contas/{id:\\d+}")
    Map<String, Long> alterarConta(@PathVariable Long imovel, @PathVariable Long id, @RequestBody Servico.Dados d) {
        return Map.of("id", servico.salvarServico(imovel, id, d).getId());
    }

    @DeleteMapping("/contas/{id:\\d+}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluirConta(@PathVariable Long imovel, @PathVariable Long id) {
        servico.excluirServico(imovel, id);
    }

    @PostMapping("/contas/{conta:\\d+}/faturas")
    @ResponseStatus(HttpStatus.CREATED)
    FaturaDto incluirFatura(@PathVariable Long imovel, @PathVariable Long conta, @RequestBody Fatura.Dados d) {
        return FaturaDto.de(servico.salvarFatura(imovel, conta, null, d));
    }

    @PutMapping("/contas/{conta:\\d+}/faturas/{id:\\d+}")
    FaturaDto alterarFatura(@PathVariable Long imovel, @PathVariable Long conta, @PathVariable Long id,
                            @RequestBody Fatura.Dados d) {
        return FaturaDto.de(servico.salvarFatura(imovel, conta, id, d));
    }

    @DeleteMapping("/contas/{conta:\\d+}/faturas/{id:\\d+}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluirFatura(@PathVariable Long imovel, @PathVariable Long conta, @PathVariable Long id) {
        servico.excluirFatura(imovel, conta, id);
    }

    // ---------- Gastos de implantação e adaptação ----------

    @GetMapping("/gastos")
    @Transactional(readOnly = true)
    List<GastoDto> gastos(@PathVariable Long imovel) {
        servico.imovel(imovel);
        List<Gasto> lista = servico.gastosDo(imovel);
        Map<Long, ItemApoioImovel> a = apoio();
        Map<Long, String> c = contratos(lista.stream().map(Gasto::getContratoId).collect(Collectors.toSet()));
        return lista.stream().map(g -> new GastoDto(g.getId(), g.getCategoriaId(),
                a.containsKey(g.getCategoriaId()) ? a.get(g.getCategoriaId()).getDescricao() : null, g.getDataGasto(),
                g.getDescricao(), g.getValor(), g.getFornecedor(), g.getDocumento(), g.getProcesso(), g.getContratoId(),
                c.get(g.getContratoId()), g.getObservacao(), Versao.de(g))).toList();
    }

    @PostMapping("/gastos")
    @ResponseStatus(HttpStatus.CREATED)
    Map<String, Long> incluirGasto(@PathVariable Long imovel, @RequestBody Gasto.Dados d) {
        return Map.of("id", servico.salvarGasto(imovel, null, d).getId());
    }

    @PutMapping("/gastos/{id:\\d+}")
    Map<String, Long> alterarGasto(@PathVariable Long imovel, @PathVariable Long id, @RequestBody Gasto.Dados d) {
        return Map.of("id", servico.salvarGasto(imovel, id, d).getId());
    }

    @DeleteMapping("/gastos/{id:\\d+}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluirGasto(@PathVariable Long imovel, @PathVariable Long id) {
        servico.excluirGasto(imovel, id);
    }
}
