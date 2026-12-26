package br.gov.sp.defensoria.grp.obras.api;

import br.gov.sp.defensoria.grp.comum.Versao;
import br.gov.sp.defensoria.grp.comum.regras.ListaSistema;
import br.gov.sp.defensoria.grp.comum.regras.ListasDoSistema;
import br.gov.sp.defensoria.grp.contratos.ContratosParaObras.Contrato;
import br.gov.sp.defensoria.grp.contratos.ContratosParaObras.Pessoa;
import br.gov.sp.defensoria.grp.obras.aplicacao.AudespService;
import br.gov.sp.defensoria.grp.obras.aplicacao.AudespService.Arquivo;
import br.gov.sp.defensoria.grp.obras.aplicacao.ObrasService;
import br.gov.sp.defensoria.grp.obras.aplicacao.ObrasService.GrupoSituacao;
import br.gov.sp.defensoria.grp.obras.aplicacao.ObrasService.ObraComContrato;
import br.gov.sp.defensoria.grp.obras.aplicacao.PlanilhaService;
import br.gov.sp.defensoria.grp.obras.dominio.DocumentoAudesp;
import br.gov.sp.defensoria.grp.obras.dominio.EnvioAudesp;
import br.gov.sp.defensoria.grp.obras.dominio.ItemPlanilha;
import br.gov.sp.defensoria.grp.obras.dominio.Obra;
import br.gov.sp.defensoria.grp.obras.dominio.SituacaoObra;
import br.gov.sp.defensoria.grp.obras.dominio.TermoAditivoAudesp;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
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
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Obras: cadastro, situações, atualização semestral e arquivos do Audesp (TCE-SP). */
@RestController
@RequestMapping("/api/v1/obras")
@Transactional
class ObraController {

    private final ObrasService obras;
    private final AudespService audesp;
    private final PlanilhaService planilhas;
    private final ListasDoSistema listas;

    ObraController(ObrasService obras, AudespService audesp, PlanilhaService planilhas,
                   ListasDoSistema listas) {
        this.listas = listas;
        this.obras = obras;
        this.audesp = audesp;
        this.planilhas = planilhas;
    }

    // ---------- DTOs ----------

    record Item(Integer codigo, String descricao) {
        static Item de(Map<String, String> nomes, int codigo) {
            return new Item(codigo, nomes.get(String.valueOf(codigo)));
        }
    }

    record PessoaDto(String tipoPessoa, String documento, String nome) {
        static PessoaDto de(Pessoa p) {
            return new PessoaDto(p.tipoPessoa(), p.documento(), p.nome());
        }
    }

    record ContratoDto(Long id, Long unidadeGestoraId, String unidadeGestoraCodigo, String unidadeGestoraNome,
                       boolean ugComCodigosAudesp, String numeroAno, String processo, String situacao, String objeto,
                       String formaContratacao, String numeroLicitacao, BigDecimal valorOriginal, BigDecimal valorAtual,
                       LocalDate dataAssinatura, LocalDate dataInicioVigencia, LocalDate dataFinal,
                       LocalDate dataFinalAtual, List<PessoaDto> fornecedores) {
        static ContratoDto de(Contrato c) {
            return new ContratoDto(c.id(), c.unidadeGestoraId(), c.unidadeGestoraCodigo(), c.unidadeGestoraNome(),
                    c.audespMunicipio() != null && c.audespEntidade() != null, c.numeroAno(), c.processo(),
                    c.situacao(), c.objeto(), c.formaContratacao(), c.numeroLicitacao(), c.valorOriginal(),
                    c.valorAtual(), c.dataAssinatura(), c.dataInicioVigencia(), c.dataFinal(), c.dataFinalAtual(),
                    c.fornecedores().stream().map(PessoaDto::de).toList());
        }
    }

    record SituacaoDto(Long id, int codigo, String descricao, GrupoSituacao grupo, LocalDate dataSituacao,
                       LocalDate dataParalisacao, String motivo, Instant criadoEm, String criadoPor) {
        static SituacaoDto de(SituacaoObra s) {
            return s == null ? null : new SituacaoDto(s.getId(), s.getCodigo(), s.getDescricao(), GrupoSituacao.de(s),
                    s.getDataSituacao(), s.getDataParalisacao(), s.getMotivo(), s.getCriadoEm(), s.getCriadoPor());
        }
    }

    record ObraResumoDto(Long id, String nome, Item categoria, Item tipoObraServico, ContratoDto contrato,
                         SituacaoDto situacaoAtual, GrupoSituacao grupo, String local) {
        /** Com os nomes das listas já lidos, para não consultar a cada obra. */
        static Function<ObraComContrato, ObraResumoDto> com(ListasDoSistema listas) {
            Map<String, String> categorias = listas.nomes(ListaSistema.AUDESP_CATEGORIA);
            Map<String, String> tipos = listas.nomes(ListaSistema.AUDESP_TIPO_OBRA_SERVICO);
            return x -> de(x, categorias, tipos);
        }

        private static ObraResumoDto de(ObraComContrato x, Map<String, String> categorias, Map<String, String> tipos) {
            Obra o = x.obra();
            String local = o.getEnderecos().isEmpty() ? null : o.getEnderecos().getFirst().getDescricao();
            return new ObraResumoDto(o.getId(), o.getNome(), Item.de(categorias, o.getCategoria()),
                    Item.de(tipos, o.getTipoObraServico()), ContratoDto.de(x.contrato()),
                    SituacaoDto.de(x.situacaoAtual()), GrupoSituacao.de(x.situacaoAtual()), local);
        }
    }

    record EnderecoDto(Integer municipioAudesp, String municipioNome, String descricao, BigDecimal latitude,
                       BigDecimal longitude) {
    }

    record LicencaDto(String tipo, String numero, LocalDate dataEmissao, LocalDate dataValidade) {
    }

    record ObraDto(Long id, String nome, ContratoDto contrato, SituacaoDto situacaoAtual, GrupoSituacao grupo,
                   int categoria, int tipoObjeto, int tipoContrato, String codigoContratoAudesp,
                   String codigoEditalAudesp, String itensLicitacao, Integer numeroParcelas, BigDecimal valorParcela,
                   String subcontratadaTipoPessoa, String subcontratadaDocumento, String subcontratadaNome,
                   Integer fonteRecursoAudesp, Integer areaAtuacao, int tipoObraServico, int regimeExecucao,
                   boolean remanescente, String codigoEditalRemanescente, boolean licencaAmbiental,
                   LocalDate dataInicioObra, Integer prazoExecucaoDias, LocalDate dataPrevistaTermino,
                   String responsavelTecnico, String artRrt, String observacao, List<EnderecoDto> enderecos,
                   List<LicencaDto> licencas, Instant criadoEm, String criadoPor, Instant alteradoEm,
                   String alteradoPor, Versao versao) {
    }

    private ObraDto dto(Obra o) {
        SituacaoObra atual = obras.situacoesAtuais(List.of(o.getId())).get(o.getId());
        LocalDate termino = o.getDataInicioObra() == null || o.getPrazoExecucaoDias() == null ? null
                : o.getDataInicioObra().plusDays(o.getPrazoExecucaoDias() - 1L);
        return new ObraDto(o.getId(), o.getNome(), ContratoDto.de(obras.contrato(o)), SituacaoDto.de(atual),
                GrupoSituacao.de(atual), o.getCategoria(), o.getTipoObjeto(), o.getTipoContrato(),
                o.getCodigoContratoAudesp(), o.getCodigoEditalAudesp(), o.getItensLicitacao(), o.getNumeroParcelas(),
                o.getValorParcela(), o.getSubcontratadaTipoPessoa(), o.getSubcontratadaDocumento(),
                o.getSubcontratadaNome(), o.getFonteRecursoAudesp(), o.getAreaAtuacao(), o.getTipoObraServico(),
                o.getRegimeExecucao(), o.isRemanescente(), o.getCodigoEditalRemanescente(), o.isLicencaAmbiental(),
                o.getDataInicioObra(), o.getPrazoExecucaoDias(), termino, o.getResponsavelTecnico(), o.getArtRrt(),
                o.getObservacao(),
                o.getEnderecos().stream().map(e -> new EnderecoDto(e.getMunicipioAudesp(), e.getMunicipioNome(),
                        e.getDescricao(), e.getLatitude(), e.getLongitude())).toList(),
                o.getLicencas().stream().map(l -> new LicencaDto(l.getTipo(), l.getNumero(), l.getDataEmissao(),
                        l.getDataValidade())).toList(),
                o.getCriadoEm(), o.getCriadoPor(), o.getAlteradoEm() != null ? o.getAlteradoEm() : o.getCriadoEm(),
                o.getAlteradoPor() != null ? o.getAlteradoPor() : o.getCriadoPor(), Versao.de(o));
    }

    record ObraRequest(Long contratoId,
                       @NotBlank(message = "Informe o nome da obra") String nome,
                       @NotNull(message = "Escolha se é obra ou serviço de engenharia") Integer categoria,
                       Integer tipoObjeto, Integer tipoContrato, String codigoContratoAudesp,
                       String codigoEditalAudesp, String itensLicitacao, Integer numeroParcelas,
                       BigDecimal valorParcela, String subcontratadaTipoPessoa, String subcontratadaDocumento,
                       String subcontratadaNome, Integer fonteRecursoAudesp, Integer areaAtuacao,
                       @NotNull(message = "Escolha o tipo de obra ou serviço") Integer tipoObraServico,
                       @NotNull(message = "Escolha o regime de execução") Integer regimeExecucao,
                       Boolean remanescente, String codigoEditalRemanescente, Boolean licencaAmbiental,
                       LocalDate dataInicioObra, Integer prazoExecucaoDias, String responsavelTecnico, String artRrt,
                       String observacao, List<EnderecoDto> enderecos, List<LicencaDto> licencas) {

        Obra.Dados dados() {
            return new Obra.Dados(nome, categoria, tipoObjeto == null ? 19 : tipoObjeto,
                    tipoContrato == null ? 1 : tipoContrato, codigoContratoAudesp, codigoEditalAudesp,
                    itensLicitacao, numeroParcelas, valorParcela, subcontratadaTipoPessoa, subcontratadaDocumento,
                    subcontratadaNome, fonteRecursoAudesp, areaAtuacao, tipoObraServico, regimeExecucao,
                    Boolean.TRUE.equals(remanescente), codigoEditalRemanescente, Boolean.TRUE.equals(licencaAmbiental),
                    dataInicioObra, prazoExecucaoDias, responsavelTecnico, artRrt, observacao,
                    enderecos == null ? List.of() : enderecos.stream().map(e -> new Obra.Endereco(e.municipioAudesp(),
                            e.municipioNome(), e.descricao(), e.latitude(), e.longitude())).toList(),
                    licencas == null ? List.of() : licencas.stream().map(l -> new Obra.Licenca(l.tipo(), l.numero(),
                            l.dataEmissao(), l.dataValidade())).toList());
        }
    }

    // ---------- Listas de valores ----------

    /** Um período de um item da lista. A tela mostra os que estão em uso e o que a obra já tinha. */
    record DominioDto(int codigo, String descricao, LocalDate inicio, LocalDate fim) {
    }

    @GetMapping("/dominios")
    Map<String, List<DominioDto>> dominios() {
        Map<String, List<DominioDto>> m = new LinkedHashMap<>();
        m.put("categoria", dominio(ListaSistema.AUDESP_CATEGORIA));
        m.put("tipoObjeto", dominio(ListaSistema.AUDESP_TIPO_OBJETO));
        m.put("tipoContrato", dominio(ListaSistema.AUDESP_TIPO_CONTRATO));
        m.put("regimeExecucao", dominio(ListaSistema.AUDESP_REGIME_EXECUCAO));
        m.put("areaAtuacao", dominio(ListaSistema.AUDESP_AREA_ATUACAO));
        m.put("tipoObraServico", dominio(ListaSistema.AUDESP_TIPO_OBRA_SERVICO));
        m.put("situacaoObra", dominio(ListaSistema.AUDESP_SITUACAO_OBRA));
        m.put("fonteRecurso", dominio(ListaSistema.AUDESP_FONTE_RECURSO));
        return m;
    }

    private List<DominioDto> dominio(ListaSistema lista) {
        return listas.periodos(lista).stream().map(i -> new DominioDto(Integer.parseInt(i.getCodigo()),
                i.getDescricao(), i.getInicio(), i.getFim())).toList();
    }

    // ---------- Obras ----------

    @GetMapping
    List<ObraResumoDto> pesquisar(@RequestParam(required = false) String texto,
                                  @RequestParam(required = false) GrupoSituacao situacao,
                                  @RequestParam(required = false) Long unidadeGestoraId) {
        return obras.pesquisar(texto, situacao, unidadeGestoraId).stream().map(ObraResumoDto.com(listas)).toList();
    }

    @GetMapping("/contratos-disponiveis")
    List<ContratoDto> contratosDisponiveis(@RequestParam(required = false) String texto) {
        return obras.contratosDisponiveis(texto).stream().map(ContratoDto::de).toList();
    }

    @GetMapping("/{id:\\d+}")
    ObraDto consultar(@PathVariable Long id) {
        return dto(obras.obra(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ObraDto incluir(@Valid @RequestBody ObraRequest r) {
        return dto(obras.incluir(r.contratoId(), r.dados()));
    }

    @PutMapping("/{id:\\d+}")
    ObraDto alterar(@PathVariable Long id, @Valid @RequestBody ObraRequest r) {
        return dto(obras.alterar(id, r.dados()));
    }

    @DeleteMapping("/{id:\\d+}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluir(@PathVariable Long id) {
        obras.excluir(id);
    }

    // ---------- Situações ----------

    record SituacaoRequest(@NotNull(message = "Escolha a situação") Integer codigo,
                           @NotNull(message = "Informe a data da situação") LocalDate dataSituacao,
                           LocalDate dataParalisacao, String motivo) {
    }

    @GetMapping("/{id:\\d+}/situacoes")
    List<SituacaoDto> situacoes(@PathVariable Long id) {
        return obras.historico(id).stream().map(SituacaoDto::de).toList();
    }

    @PostMapping("/{id:\\d+}/situacoes")
    @ResponseStatus(HttpStatus.CREATED)
    SituacaoDto incluirSituacao(@PathVariable Long id, @Valid @RequestBody SituacaoRequest r) {
        return SituacaoDto.de(obras.incluirSituacao(id, r.codigo(), r.dataSituacao(), r.dataParalisacao(), r.motivo()));
    }

    @DeleteMapping("/{id:\\d+}/situacoes/{situacaoId:\\d+}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluirSituacao(@PathVariable Long id, @PathVariable Long situacaoId) {
        obras.excluirSituacao(id, situacaoId);
    }

    // ---------- Audesp ----------

    record EnvioDto(Long id, DocumentoAudesp documento, String referencia, boolean retificacao, String protocolo,
                    LocalDate dataEnvio, Instant registradoEm, String registradoPor) {
        static EnvioDto de(EnvioAudesp e) {
            return e == null ? null : new EnvioDto(e.getId(), e.getDocumento(), e.getReferencia(), e.isRetificacao(),
                    e.getProtocolo(), e.getDataEnvio(), e.getCriadoEm(), e.getCriadoPor());
        }
    }

    record DocumentoDto(DocumentoAudesp documento, String referencia, String titulo, List<String> pendencias,
                        List<String> avisos, EnvioDto ultimoEnvio) {
    }

    @GetMapping("/{id:\\d+}/audesp")
    List<DocumentoDto> conferencia(@PathVariable Long id) {
        return audesp.conferencia(id).stream().map(d -> new DocumentoDto(d.documento(), d.referencia(), d.titulo(),
                d.pendencias(), d.avisos(), EnvioDto.de(d.ultimoEnvio()))).toList();
    }

    static ResponseEntity<byte[]> baixar(Arquivo a) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(a.nome(), StandardCharsets.UTF_8).build().toString())
                .contentType(MediaType.parseMediaType(a.tipo()))
                .body(a.conteudo());
    }

    @GetMapping("/{id:\\d+}/audesp/arquivo")
    ResponseEntity<byte[]> arquivo(@PathVariable Long id, @RequestParam DocumentoAudesp documento,
                                   @RequestParam(required = false) String referencia) {
        return baixar(audesp.gerar(id, documento, referencia));
    }

    record EnvioRequest(@NotNull(message = "Informe o documento") DocumentoAudesp documento, String referencia,
                        String protocolo, LocalDate dataEnvio) {
    }

    @GetMapping("/{id:\\d+}/envios")
    List<EnvioDto> envios(@PathVariable Long id) {
        return audesp.envios(id).stream().map(EnvioDto::de).toList();
    }

    @PostMapping("/{id:\\d+}/envios")
    @ResponseStatus(HttpStatus.CREATED)
    EnvioDto registrarEnvio(@PathVariable Long id, @Valid @RequestBody EnvioRequest r) {
        return EnvioDto.de(audesp.registrarEnvio(id, r.documento(), r.referencia(), r.protocolo(), r.dataEnvio()));
    }

    @GetMapping("/{id:\\d+}/envios/{envioId:\\d+}/arquivo")
    ResponseEntity<byte[]> arquivoEnviado(@PathVariable Long id, @PathVariable Long envioId) {
        return baixar(audesp.arquivoEnviado(id, envioId));
    }

    @DeleteMapping("/{id:\\d+}/envios/{envioId:\\d+}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluirEnvio(@PathVariable Long id, @PathVariable Long envioId) {
        audesp.excluirEnvio(id, envioId);
    }

    // ---------- Planilha orçamentária (FARO) ----------

    record ItemPlanilhaDto(String fonte, String dataBase, String etapa, String subetapa, String codigo,
                           String descricao, String unidade, BigDecimal quantidade, BigDecimal custoUnitario,
                           BigDecimal custoTotal, BigDecimal bdi, BigDecimal precoUnitario, BigDecimal precoTotal) {
        static ItemPlanilhaDto de(ItemPlanilha.Linha l) {
            return new ItemPlanilhaDto(l.fonte(), l.dataBase(), l.etapa(), l.subetapa(), l.codigo(), l.descricao(),
                    l.unidade(), l.quantidade(), l.custoUnitario(), l.custoTotal(), l.bdi(), l.precoUnitario(),
                    l.precoTotal());
        }
    }

    record PlanilhaDto(List<ItemPlanilhaDto> itens, BigDecimal custoTotal, BigDecimal precoTotal, List<String> avisos,
                       boolean exigeFaro, BigDecimal limiteFaro, String arquivo, Instant importadaEm, String importadaPor) {
    }

    private PlanilhaDto planilhaDto(Long id, PlanilhaService.Resumo r) {
        var contrato = obras.contrato(obras.obra(id));
        return new PlanilhaDto(r.itens().stream().map(ItemPlanilhaDto::de).toList(), r.custoTotal(), r.precoTotal(),
                r.avisos(), planilhas.exigeFaro(contrato), planilhas.limiteFaro(contrato), r.arquivo(), r.importadaEm(),
                r.importadaPor());
    }

    @GetMapping("/{id:\\d+}/planilha")
    PlanilhaDto planilha(@PathVariable Long id) {
        return planilhaDto(id, planilhas.resumo(id));
    }

    /** Importa a planilha do Excel no leiaute do FARO; troca a planilha anterior inteira. */
    @PostMapping(path = "/{id:\\d+}/planilha", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    PlanilhaDto importarPlanilha(@PathVariable Long id, @RequestPart("arquivo") MultipartFile arquivo)
            throws IOException {
        return planilhaDto(id, planilhas.importar(id, arquivo.getOriginalFilename(), arquivo.getBytes()));
    }

    @DeleteMapping("/{id:\\d+}/planilha")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluirPlanilha(@PathVariable Long id) {
        planilhas.excluir(id);
    }

    @GetMapping("/planilha-modelo")
    ResponseEntity<byte[]> modeloPlanilha() {
        return baixar(new Arquivo("modelo-planilha-faro.xlsx", PlanilhaService.modelo(), Arquivo.XLSX));
    }

    // ---------- Termos aditivos ----------

    record TermoDto(Long aditivoId, int sequencia, String nome, String tipo, BigDecimal valor, LocalDate dataAssinatura,
                    LocalDate dataFinal, String codigoTermoAudesp, String numeroTermo, boolean alteraFornecedor,
                    boolean alteraValorUnitario, String fundamentoLegal, Versao versao) {
        static TermoDto de(AudespService.Termo t) {
            TermoAditivoAudesp d = t.dados();
            return new TermoDto(t.aditivo().id(), t.sequencia(), t.aditivo().nome(), t.aditivo().tipo(),
                    t.aditivo().valor(), t.aditivo().dataAssinatura(), t.aditivo().dataFinal(),
                    d == null ? null : d.getCodigoTermoAudesp(), d == null ? null : d.getNumeroTermo(),
                    d != null && d.isAlteraFornecedor(), d != null && d.isAlteraValorUnitario(),
                    d == null ? null : d.getFundamentoLegal(), Versao.de(d));
        }
    }

    record TermoRequest(String codigoTermoAudesp, String numeroTermo, Boolean alteraFornecedor,
                        Boolean alteraValorUnitario, String fundamentoLegal) {
    }

    @GetMapping("/{id:\\d+}/termos")
    List<TermoDto> termos(@PathVariable Long id) {
        return audesp.termos(id).stream().map(TermoDto::de).toList();
    }

    @PutMapping("/{id:\\d+}/termos/{aditivoId:\\d+}")
    TermoDto alterarTermo(@PathVariable Long id, @PathVariable Long aditivoId, @RequestBody TermoRequest r) {
        audesp.alterarTermo(id, aditivoId, r.codigoTermoAudesp(), r.numeroTermo(),
                Boolean.TRUE.equals(r.alteraFornecedor()), Boolean.TRUE.equals(r.alteraValorUnitario()),
                r.fundamentoLegal());
        return audesp.termos(id).stream().filter(t -> t.aditivo().id().equals(aditivoId)).findFirst()
                .map(TermoDto::de).orElseThrow();
    }
}
