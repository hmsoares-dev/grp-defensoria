package br.gov.sp.defensoria.grp.imoveis.api;

import br.gov.sp.defensoria.grp.comum.Versao;
import br.gov.sp.defensoria.grp.contratos.ContratosParaImoveis;
import br.gov.sp.defensoria.grp.contratos.ContratosParaImoveis.Alteracao;
import br.gov.sp.defensoria.grp.contratos.ContratosParaImoveis.Reajuste;
import br.gov.sp.defensoria.grp.contratos.ContratosParaObras.Contrato;
import br.gov.sp.defensoria.grp.contratos.ContratosParaObras.Pessoa;
import br.gov.sp.defensoria.grp.imoveis.aplicacao.ApoioImoveisService;
import br.gov.sp.defensoria.grp.imoveis.aplicacao.CustoImovelService;
import br.gov.sp.defensoria.grp.imoveis.aplicacao.ImoveisService;
import br.gov.sp.defensoria.grp.imoveis.aplicacao.ImoveisService.DadosVinculoContrato;
import br.gov.sp.defensoria.grp.imoveis.aplicacao.ImoveisService.DadosVinculoObra;
import br.gov.sp.defensoria.grp.imoveis.dominio.ContratoImovel;
import br.gov.sp.defensoria.grp.imoveis.dominio.Imovel;
import br.gov.sp.defensoria.grp.imoveis.dominio.ItemApoioImovel;
import br.gov.sp.defensoria.grp.imoveis.dominio.ObraImovel;
import br.gov.sp.defensoria.grp.imoveis.dominio.Ocupacao;
import br.gov.sp.defensoria.grp.obras.ObrasParaImoveis;
import br.gov.sp.defensoria.grp.unidades.UnidadesDaDefensoria;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Imóveis (Unidades) e os contratos e obras ligados a cada um. */
@RestController
@RequestMapping("/api/v1/imoveis")
@Transactional
class ImovelController {

    /** Cadastro do imóvel com as características respondidas (id da característica → resposta). */
    record DadosImovel(String nome, String sigla, Long regionalId, Set<Long> unidades, Long tipoImovelId, Boolean ativo, String cep,
                       String logradouro, String numero, String complemento, String bairro, String municipio,
                       String uf, String matricula, String cartorio, String inscricaoIptu, String proprietario,
                       String instrumentoCessao, LocalDate cessaoFim, LocalDate dataOcupacao,
                       LocalDate dataDesocupacao, BigDecimal valorImovel, BigDecimal areaTerreno,
                       BigDecimal areaConstruida, Integer pisos, Integer elevadores, Integer vagasServidores,
                       Integer vagasVisitantes, Integer vagasPcd, Integer acessosEntrada, String observacao,
                       Map<Long, String> caracteristicas) {
        Imovel.Dados dados() {
            return new Imovel.Dados(nome, sigla, regionalId, unidades, tipoImovelId, ativo, cep, logradouro, numero, complemento,
                    bairro, municipio, uf, matricula, cartorio, inscricaoIptu, proprietario, instrumentoCessao,
                    cessaoFim, dataOcupacao, dataDesocupacao, valorImovel, areaTerreno, areaConstruida, pisos,
                    elevadores, vagasServidores, vagasVisitantes, vagasPcd, acessosEntrada, observacao);
        }
    }

    /** Unidade da Defensoria que fica no imóvel. */
    record UnidadeRef(Long id, String nome) {
    }

    record ResumoDto(Long id, String nome, String sigla, Long regionalId, String regional, List<UnidadeRef> unidades, Long tipoImovelId,
                     String tipoImovel, Ocupacao ocupacao,
                     String endereco, String municipio, BigDecimal areaConstruida, boolean ativo) {
    }

    record ImovelDto(Long id, String nome, String sigla, Long regionalId, String regional, List<UnidadeRef> unidades, Long tipoImovelId,
                     String tipoImovel, Ocupacao ocupacao,
                     boolean ativo, String cep, String logradouro, String numero, String complemento, String bairro,
                     String municipio, String uf, String matricula, String cartorio, String inscricaoIptu,
                     String proprietario, String instrumentoCessao, LocalDate cessaoFim, LocalDate dataOcupacao,
                     LocalDate dataDesocupacao, BigDecimal valorImovel, BigDecimal areaTerreno,
                     BigDecimal areaConstruida, Short pisos, Short elevadores, Short vagasServidores,
                     Short vagasVisitantes, Short vagasPcd, Short acessosEntrada, String observacao,
                     Map<Long, String> caracteristicas, String criadoPor, Instant criadoEm, String alteradoPor,
                     Instant alteradoEm, Versao versao) {
    }

    record ContratoDto(Long id, int numero, int ano, String numeroAno, String processo, String situacao, String objeto,
                       BigDecimal valorAtual, LocalDate dataInicioVigencia, LocalDate dataFinal, List<String> fornecedores) {
        static ContratoDto de(Contrato c) {
            return new ContratoDto(c.id(), c.numero(), c.ano(), c.numeroAno(), c.processo(), c.situacao(), c.objeto(),
                    c.valorAtual(), c.dataInicioVigencia(), c.dataFinalAtual() != null ? c.dataFinalAtual() : c.dataFinal(),
                    c.fornecedores().stream().map(Pessoa::nome).toList());
        }
    }

    record VinculoContratoDto(Long id, Long tipoContratoId, String tipoContrato, boolean locacao,
                              BigDecimal percentualRateio, String observacao, ContratoDto contrato, boolean comReajuste,
                              String indiceReajuste, LocalDate dataBaseReajuste, LocalDate proximoReajuste,
                              List<Alteracao> alteracoes, Versao versao) {
    }

    record ObraDto(Long vinculoId, Long obraId, String nome, String observacao, Integer situacaoCodigo,
                   String situacaoDescricao, LocalDate dataInicio, LocalDate recebimentoDefinitivo, ContratoDto contrato) {
    }

    record ObraOpcaoDto(Long id, String nome, String contrato, String situacao) {
    }

    private final ImoveisService servico;
    private final ApoioImoveisService apoio;
    private final ContratosParaImoveis contratos;
    private final ObrasParaImoveis obras;
    private final UnidadesDaDefensoria unidades;

    ImovelController(ImoveisService servico, ApoioImoveisService apoio, ContratosParaImoveis contratos,
                     ObrasParaImoveis obras, UnidadesDaDefensoria unidades) {
        this.unidades = unidades;
        this.servico = servico;
        this.apoio = apoio;
        this.contratos = contratos;
        this.obras = obras;
    }

    private Map<Long, ItemApoioImovel> apoio() {
        return apoio.todos().stream().collect(Collectors.toMap(ItemApoioImovel::getId, Function.identity()));
    }

    private static String descricao(Map<Long, ItemApoioImovel> apoio, Long id) {
        ItemApoioImovel i = id == null ? null : apoio.get(id);
        return i == null ? null : i.getDescricao();
    }

    private static String nome(Map<Long, String> nomes, Long id) {
        return id == null ? null : nomes.get(id);
    }

    private static List<UnidadeRef> unidades(Imovel i, Map<Long, String> nomes) {
        return i.getUnidades().stream().map(id -> new UnidadeRef(id, nomes.get(id)))
                .sorted(Comparator.comparing(UnidadeRef::nome)).toList();
    }

    private ImovelDto dto(Imovel i) {
        Map<Long, ItemApoioImovel> a = apoio();
        Map<Long, String> nomes = unidades.nomes();
        return new ImovelDto(i.getId(), i.getNome(), i.getSigla(), i.getRegionalId(), nome(nomes, i.getRegionalId()),
                unidades(i, nomes),
                i.getTipoImovelId(), descricao(a, i.getTipoImovelId()), i.getOcupacao(), i.isAtivo(), i.getCep(), i.getLogradouro(), i.getNumero(), i.getComplemento(),
                i.getBairro(), i.getMunicipio(), i.getUf(), i.getMatricula(), i.getCartorio(), i.getInscricaoIptu(),
                i.getProprietario(), i.getInstrumentoCessao(), i.getCessaoFim(), i.getDataOcupacao(),
                i.getDataDesocupacao(), i.getValorImovel(), i.getAreaTerreno(), i.getAreaConstruida(), i.getPisos(),
                i.getElevadores(), i.getVagasServidores(), i.getVagasVisitantes(), i.getVagasPcd(),
                i.getAcessosEntrada(), i.getObservacao(), i.getCaracteristicas(), i.getCriadoPor(), i.getCriadoEm(),
                i.getAlteradoPor(), i.getAlteradoEm(), Versao.de(i));
    }

    @GetMapping
    @Transactional(readOnly = true)
    List<ResumoDto> listar() {
        Map<Long, ItemApoioImovel> a = apoio();
        Map<Long, String> nomes = unidades.nomes();
        return servico.imoveis().stream().map(i -> new ResumoDto(i.getId(), i.getNome(), i.getSigla(),
                i.getRegionalId(), nome(nomes, i.getRegionalId()), unidades(i, nomes), i.getTipoImovelId(), descricao(a, i.getTipoImovelId()),
                i.getOcupacao(), i.enderecoResumido(),
                i.getMunicipio(), i.getAreaConstruida(), i.isAtivo())).toList();
    }

    @GetMapping("/{id:\\d+}")
    @Transactional(readOnly = true)
    ImovelDto obter(@PathVariable Long id) {
        return dto(servico.imovel(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ImovelDto incluir(@RequestBody DadosImovel d) {
        return dto(servico.salvar(null, d.dados(), d.caracteristicas()));
    }

    @PutMapping("/{id:\\d+}")
    ImovelDto alterar(@PathVariable Long id, @RequestBody DadosImovel d) {
        return dto(servico.salvar(id, d.dados(), d.caracteristicas()));
    }

    @DeleteMapping("/{id:\\d+}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluir(@PathVariable Long id) {
        servico.excluir(id);
    }

    // ---------- Contratos do imóvel ----------

    @GetMapping("/contratos-disponiveis")
    @Transactional(readOnly = true)
    List<ContratoDto> contratosDisponiveis(@RequestParam(required = false) String texto) {
        return contratos.pesquisar(texto).stream().map(ContratoDto::de).toList();
    }

    @GetMapping("/{id:\\d+}/contratos")
    @Transactional(readOnly = true)
    List<VinculoContratoDto> contratosDoImovel(@PathVariable Long id) {
        servico.imovel(id);
        List<ContratoImovel> vinculos = servico.contratosDo(id);
        List<Long> ids = vinculos.stream().map(ContratoImovel::getContratoId).toList();
        Map<Long, Contrato> porId = contratos.contratos(ids).stream().collect(Collectors.toMap(Contrato::id, Function.identity()));
        Map<Long, Reajuste> reajustes = contratos.reajustes(ids).stream()
                .collect(Collectors.toMap(Reajuste::contratoId, Function.identity()));
        Map<Long, ItemApoioImovel> a = apoio();
        return vinculos.stream().filter(v -> porId.containsKey(v.getContratoId())).map(v -> {
            ItemApoioImovel tipo = a.get(v.getTipoContratoId());
            Reajuste r = reajustes.get(v.getContratoId());
            return new VinculoContratoDto(v.getId(), v.getTipoContratoId(), tipo == null ? null : tipo.getDescricao(),
                    tipo != null && "LOCACAO".equals(tipo.getCodigo()), v.getPercentualRateio(), v.getObservacao(),
                    ContratoDto.de(porId.get(v.getContratoId())), r != null && r.comReajuste(),
                    r == null ? null : r.indice(), r == null ? null : r.dataBase(), CustoImovelService.proximoReajuste(r),
                    contratos.alteracoes(v.getContratoId()), Versao.de(v));
        }).toList();
    }

    @PostMapping("/{id:\\d+}/contratos")
    @ResponseStatus(HttpStatus.CREATED)
    Map<String, Long> vincularContrato(@PathVariable Long id, @RequestBody DadosVinculoContrato d) {
        return Map.of("id", servico.vincularContrato(id, null, d).getId());
    }

    @PutMapping("/{id:\\d+}/contratos/{vinculo:\\d+}")
    Map<String, Long> alterarVinculoContrato(@PathVariable Long id, @PathVariable Long vinculo,
                                             @RequestBody DadosVinculoContrato d) {
        return Map.of("id", servico.vincularContrato(id, vinculo, d).getId());
    }

    @DeleteMapping("/{id:\\d+}/contratos/{vinculo:\\d+}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void desvincularContrato(@PathVariable Long id, @PathVariable Long vinculo) {
        servico.desvincularContrato(id, vinculo);
    }

    // ---------- Obras do imóvel ----------

    @GetMapping("/obras-disponiveis")
    @Transactional(readOnly = true)
    List<ObraOpcaoDto> obrasDisponiveis(@RequestParam(required = false) String texto) {
        List<ObrasParaImoveis.Obra> lista = obras.pesquisar(texto);
        Map<Long, Contrato> c = contratos.contratos(lista.stream().map(ObrasParaImoveis.Obra::contratoId).toList())
                .stream().collect(Collectors.toMap(Contrato::id, Function.identity()));
        return lista.stream().map(o -> new ObraOpcaoDto(o.id(), o.nome(),
                c.containsKey(o.contratoId()) ? c.get(o.contratoId()).numeroAno() : null, o.situacaoDescricao())).toList();
    }

    @GetMapping("/{id:\\d+}/obras")
    @Transactional(readOnly = true)
    List<ObraDto> obrasDoImovel(@PathVariable Long id) {
        servico.imovel(id);
        List<ObraImovel> vinculos = servico.obrasDo(id);
        Map<Long, ObrasParaImoveis.Obra> porId = obras.obras(vinculos.stream().map(ObraImovel::getObraId).toList())
                .stream().collect(Collectors.toMap(ObrasParaImoveis.Obra::id, Function.identity()));
        Map<Long, Contrato> c = contratos.contratos(porId.values().stream().map(ObrasParaImoveis.Obra::contratoId).toList())
                .stream().collect(Collectors.toMap(Contrato::id, Function.identity()));
        return vinculos.stream().filter(v -> porId.containsKey(v.getObraId())).map(v -> {
            ObrasParaImoveis.Obra o = porId.get(v.getObraId());
            Contrato ct = c.get(o.contratoId());
            return new ObraDto(v.getId(), o.id(), o.nome(), v.getObservacao(), o.situacaoCodigo(), o.situacaoDescricao(),
                    o.dataInicio(), o.recebimentoDefinitivo(), ct == null ? null : ContratoDto.de(ct));
        }).toList();
    }

    @PostMapping("/{id:\\d+}/obras")
    @ResponseStatus(HttpStatus.CREATED)
    Map<String, Long> vincularObra(@PathVariable Long id, @RequestBody DadosVinculoObra d) {
        return Map.of("id", servico.vincularObra(id, d).getId());
    }

    @DeleteMapping("/{id:\\d+}/obras/{vinculo:\\d+}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void desvincularObra(@PathVariable Long id, @PathVariable Long vinculo) {
        servico.desvincularObra(id, vinculo);
    }
}
