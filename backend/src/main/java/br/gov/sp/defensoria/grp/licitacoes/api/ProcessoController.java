package br.gov.sp.defensoria.grp.licitacoes.api;

import br.gov.sp.defensoria.grp.comum.Versao;
import br.gov.sp.defensoria.grp.comum.api.ArquivoGuardado;
import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.contratos.ContratosParaLicitacoes;
import br.gov.sp.defensoria.grp.contratos.ContratosParaLicitacoes.Instrumento;
import br.gov.sp.defensoria.grp.contratos.ContratosParaObras.Pessoa;
import br.gov.sp.defensoria.grp.licitacoes.aplicacao.DominioPncpService;
import br.gov.sp.defensoria.grp.licitacoes.aplicacao.DominioPncpService.Tabela;
import br.gov.sp.defensoria.grp.licitacoes.aplicacao.PesquisaPrecosService;
import br.gov.sp.defensoria.grp.licitacoes.aplicacao.PncpService;
import br.gov.sp.defensoria.grp.licitacoes.aplicacao.ProcessosService.LimitesPesquisa;
import br.gov.sp.defensoria.grp.licitacoes.aplicacao.ProcessosService;
import br.gov.sp.defensoria.grp.licitacoes.aplicacao.ProcessosService.Pendencia;
import br.gov.sp.defensoria.grp.licitacoes.dominio.ArquivoProcesso;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Cotacao;
import br.gov.sp.defensoria.grp.licitacoes.dominio.DocumentoPlanejamento;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.ConclusaoParecer;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.FonteCotacao;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.Forma;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.MetodoCalculo;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.SituacaoDocumento;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.SituacaoItem;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.SituacaoProcesso;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.TipoDocumento;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.TipoItem;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Fase;
import br.gov.sp.defensoria.grp.licitacoes.dominio.FaseProcesso;
import br.gov.sp.defensoria.grp.licitacoes.dominio.ItemProcesso;
import br.gov.sp.defensoria.grp.licitacoes.dominio.ProcessoContratacao;
import br.gov.sp.defensoria.grp.licitacoes.dominio.SecaoDocumento;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Propagation;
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

/** Processos de contratação: dados, itens, pesquisa de preços, ETP/TR, fases, resultado e arquivos. */
@RestController
@RequestMapping("/api/v1/licitacoes/processos")
@Transactional
class ProcessoController {

    record ResumoDto(Long id, PlanejamentoController.UgDto unidadeGestora, int ano, int numero, String numeroAno,
                     String processoAdministrativo, Forma forma, String modalidade, String objeto, String numeroCompra,
                     Fase fase, String faseNome, SituacaoProcesso situacao, BigDecimal valorEstimado,
                     BigDecimal valorHomologado, boolean publicadoPncp, boolean pncpPendente, LocalDate dataHomologacao) {
    }

    record CotacaoDto(Long id, FonteCotacao fonte, String origem, String documento, LocalDate dataCotacao,
                      BigDecimal valorUnitario, String referencia, boolean descartada, String motivoDescarte,
                      boolean antiga, boolean destoa, Versao versao) {
    }

    record FornecedorDto(Long id, String documento, String nome) {
    }

    record ItemDto(Long id, int numeroItem, Long pcaItemId, String pcaItem, TipoItem tipo, String codigoCatalogo,
                   String descricao, String unidadeMedida, BigDecimal quantidade, BigDecimal valorUnitarioEstimado,
                   BigDecimal valorTotalEstimado, MetodoCalculo metodoCalculo, String justificativaPesquisa,
                   int criterioJulgamento, int tipoBeneficio, boolean orcamentoSigiloso, SituacaoItem situacao,
                   FornecedorDto fornecedor, Integer porteFornecedor, BigDecimal quantidadeHomologada,
                   BigDecimal valorUnitarioHomologado, BigDecimal valorTotalHomologado, LocalDate dataResultado,
                   boolean pncpResultadoEnviado, String pendenciaPesquisa, List<CotacaoDto> cotacoes, Versao versao,
                   String pdmCodigo, String pdmNome) {
    }

    record FaseDto(Long id, Fase fase, String nome, LocalDate inicio, LocalDate fim, String observacao, String registradoPor) {
    }

    record OpcaoFase(Fase fase, String nome) {
    }

    record ProcessoDto(ResumoDto resumo, String informacaoComplementar, int modalidade, int instrumentoConvocatorio,
                       String instrumento, int modoDisputa, String modo, int criterioJulgamento, String criterio,
                       int amparoLegal, String amparo, boolean srp, LocalDateTime dataAberturaProposta,
                       LocalDateTime dataEncerramentoProposta, String linkSistemaOrigem, String justificativaPresencial,
                       String agenteContratacao, String equipeApoio, String justificativaForaPca,
                       LocalDate parecerJuridicoData, ConclusaoParecer parecerJuridicoConclusao,
                       String parecerJuridicoObservacao, String disponibilidadeOrcamentaria, LocalDate autorizacaoData,
                       String autorizacaoAutoridade, String motivoSituacao, Integer pncpAno, Integer pncpSequencial,
                       Instant pncpEnviadoEm, List<OpcaoFase> sequencia, List<OpcaoFase> proximasFases,
                       List<FaseDto> historico, List<Pendencia> pendencias, List<ItemDto> itens, BigDecimal foraDaMedia,
                       String criadoPor, Instant criadoEm, Versao versao) {
    }

    record DocumentoDto(Long id, TipoDocumento tipo, SituacaoDocumento situacao, String responsavel,
                        String justificativaDispensa, Instant concluidoEm, String concluidoPor,
                        Map<SecaoDocumento, String> secoes, List<SecaoDocumento> obrigatorias, List<SecaoDocumento> faltando,
                        Versao versao) {
        static DocumentoDto de(DocumentoPlanejamento d, Function<RegraSistema, String> regras) {
            return new DocumentoDto(d.getId(), d.getTipo(), d.getSituacao(), d.getResponsavel(), d.getJustificativaDispensa(),
                    d.getConcluidoEm(), d.getConcluidoPor(), Map.copyOf(d.getSecoes()), d.obrigatorias(regras),
                    d.faltando(regras), Versao.de(d));
        }
    }

    record ArquivoDto(Long id, int tipoDocumento, String tipo, String titulo, String nomeArquivo, long tamanho,
                      Integer pncpSequencial, Instant pncpEnviadoEm, String criadoPor, Instant criadoEm) {
    }

    record DocumentoRequest(String responsavel, Map<SecaoDocumento, String> secoes) {
    }

    record JustificativaRequest(String justificativa) {
    }

    record ItensPcaRequest(List<Long> itens) {
    }

    record CalculoRequest(MetodoCalculo metodo, String justificativa) {
    }

    record FaseRequest(Fase fase, LocalDate data, String observacao) {
    }

    record MotivoRequest(String motivo) {
    }

    record EncerramentoRequest(SituacaoProcesso situacao, String motivo, LocalDate data) {
    }

    private final ProcessosService servico;
    private final DominioPncpService dominio;
    private final PncpService pncp;
    private final ContratosParaLicitacoes contratos;
    private final PesquisaPrecosService precos;

    ProcessoController(ProcessosService servico, DominioPncpService dominio, PncpService pncp,
                       ContratosParaLicitacoes contratos, PesquisaPrecosService precos) {
        this.precos = precos;
        this.servico = servico;
        this.dominio = dominio;
        this.pncp = pncp;
        this.contratos = contratos;
    }

    private static BigDecimal soma(List<ItemProcesso> itens, java.util.function.Function<ItemProcesso, BigDecimal> f) {
        return itens.stream().map(f).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private ResumoDto resumo(ProcessoContratacao p, List<ItemProcesso> itens) {
        return new ResumoDto(p.getId(), PlanejamentoController.UgDto.de(p.getUnidadeGestora()), p.getAno(), p.getNumero(),
                p.numeroAno(), p.getProcessoAdministrativo(), p.getForma(), dominio.nome(Tabela.MODALIDADE, p.getModalidade()),
                p.getObjeto(), p.getNumeroCompra(), p.getFase(), p.getFase().nome(p.getForma()), p.getSituacao(),
                soma(itens, ItemProcesso::valorTotalEstimado), soma(itens, ItemProcesso::valorTotalHomologado),
                p.publicado(), pncp.processoPendente(p), p.getDataHomologacao());
    }

    private ItemDto itemDto(ItemProcesso i, Map<Long, Pessoa> fornecedores, LimitesPesquisa limites) {
        List<BigDecimal> validos = i.precosValidos();
        BigDecimal mediana = validos.isEmpty() ? null : ItemProcesso.mediana(validos);
        List<CotacaoDto> cot = i.getCotacoes().stream().map(c -> new CotacaoDto(c.getId(), c.getFonte(), c.getOrigem(),
                c.getDocumento(), c.getDataCotacao(), c.getValorUnitario(), c.getReferencia(), c.isDescartada(),
                c.getMotivoDescarte(), limites.antiga(c), !c.isDescartada() && mediana != null && validos.size() >= 3
                && limites.destoa(c.getValorUnitario(), mediana), Versao.de(c))).toList();
        Pessoa f = i.getFornecedorId() == null ? null : fornecedores.get(i.getFornecedorId());
        return new ItemDto(i.getId(), i.getNumeroItem(), i.getItemPca() == null ? null : i.getItemPca().getId(),
                i.getItemPca() == null ? null : "PCA " + i.getItemPca().getPca().getAno() + ", item " + i.getItemPca().getNumeroItem(),
                i.getTipo(), i.getCodigoCatalogo(), i.getDescricao(), i.getUnidadeMedida(), i.getQuantidade(),
                i.getValorUnitarioEstimado(), i.valorTotalEstimado(), i.getMetodoCalculo(), i.getJustificativaPesquisa(),
                i.getCriterioJulgamento(), i.getTipoBeneficio(), i.isOrcamentoSigiloso(), i.getSituacao(),
                f == null ? null : new FornecedorDto(i.getFornecedorId(), f.documento(), f.nome()), i.getPorteFornecedor(),
                i.getQuantidadeHomologada(), i.getValorUnitarioHomologado(), i.valorTotalHomologado(), i.getDataResultado(),
                i.isPncpResultadoEnviado(), i.pendenciaPesquisa(limites.minimoPrecos()), cot, Versao.de(i),
                i.getItemPca() == null ? null : i.getItemPca().getPdmCodigo(),
                i.getItemPca() == null ? null : i.getItemPca().getPdmDescricao());
    }

    private ProcessoDto dto(ProcessoContratacao p) {
        List<ItemProcesso> itens = servico.itens(p.getId());
        Map<Long, Pessoa> fornecedores = contratos.fornecedores(itens.stream().map(ItemProcesso::getFornecedorId)
                .filter(Objects::nonNull).toList());
        List<FaseProcesso> historico = servico.historico(p.getId());
        LimitesPesquisa limites = servico.limitesPesquisa(p);
        return new ProcessoDto(resumo(p, itens), p.getInformacaoComplementar(), p.getModalidade(),
                p.getInstrumentoConvocatorio(), dominio.nome(Tabela.INSTRUMENTO_CONVOCATORIO, p.getInstrumentoConvocatorio()),
                p.getModoDisputa(), dominio.nome(Tabela.MODO_DISPUTA, p.getModoDisputa()), p.getCriterioJulgamento(),
                dominio.nome(Tabela.CRITERIO_JULGAMENTO, p.getCriterioJulgamento()), p.getAmparoLegal(),
                dominio.nome(Tabela.AMPARO_LEGAL, p.getAmparoLegal()), p.isSrp(), p.getDataAberturaProposta(),
                p.getDataEncerramentoProposta(), p.getLinkSistemaOrigem(), p.getJustificativaPresencial(),
                p.getAgenteContratacao(), p.getEquipeApoio(), p.getJustificativaForaPca(), p.getParecerJuridicoData(),
                p.getParecerJuridicoConclusao(), p.getParecerJuridicoObservacao(), p.getDisponibilidadeOrcamentaria(),
                p.getAutorizacaoData(), p.getAutorizacaoAutoridade(), p.getMotivoSituacao(),
                p.getPncpAno() == null ? null : p.getPncpAno().intValue(), p.getPncpSequencial(), p.getPncpEnviadoEm(),
                Fase.sequencia(p.getForma()).stream().map(f -> new OpcaoFase(f, f.nome(p.getForma()))).toList(),
                p.proximasFases().stream().map(f -> new OpcaoFase(f, f.nome(p.getForma()))).toList(),
                historico.stream().map(f -> new FaseDto(f.getId(), f.getFase(), f.getFase().nome(p.getForma()), f.getInicio(),
                        f.getFim(), f.getObservacao(), f.getCriadoPor())).toList(),
                servico.pendencias(p.getId()), itens.stream().map(i -> itemDto(i, fornecedores, limites)).toList(),
                limites.foraDaMedia(), p.getCriadoPor(), p.getCriadoEm(), Versao.de(p));
    }

    @GetMapping
    @Transactional(readOnly = true)
    List<ResumoDto> listar() {
        return servico.processos().stream().map(p -> resumo(p, servico.itens(p.getId()))).toList();
    }

    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    ProcessoDto processo(@PathVariable Long id) {
        return dto(servico.processo(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ProcessoDto criar(@RequestBody ProcessoContratacao.Dados d) {
        return dto(servico.criar(d));
    }

    @PutMapping("/{id}")
    ProcessoDto alterar(@PathVariable Long id, @RequestBody ProcessoContratacao.Dados d) {
        return dto(servico.alterar(id, d));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluir(@PathVariable Long id) {
        servico.excluir(id);
    }

    @PutMapping("/{id}/preparatoria")
    ProcessoDto preparatoria(@PathVariable Long id, @RequestBody ProcessoContratacao.DadosPreparatoria d) {
        return dto(servico.alterarPreparatoria(id, d));
    }

    // ---------- Itens e pesquisa de preços ----------

    @PostMapping("/{id}/itens-pca")
    ProcessoDto incluirDoPca(@PathVariable Long id, @RequestBody ItensPcaRequest r) {
        servico.incluirDoPca(id, r.itens());
        return dto(servico.processo(id));
    }

    @PostMapping("/{id}/itens")
    @ResponseStatus(HttpStatus.CREATED)
    ProcessoDto incluirItem(@PathVariable Long id, @RequestBody ItemProcesso.Dados d) {
        servico.salvarItem(id, null, d);
        return dto(servico.processo(id));
    }

    @PutMapping("/{id}/itens/{itemId}")
    ProcessoDto alterarItem(@PathVariable Long id, @PathVariable Long itemId, @RequestBody ItemProcesso.Dados d) {
        servico.salvarItem(id, itemId, d);
        return dto(servico.processo(id));
    }

    @DeleteMapping("/{id}/itens/{itemId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluirItem(@PathVariable Long id, @PathVariable Long itemId) {
        servico.excluirItem(id, itemId);
    }

    @PostMapping("/{id}/itens/{itemId}/cotacoes")
    @ResponseStatus(HttpStatus.CREATED)
    ProcessoDto incluirCotacao(@PathVariable Long id, @PathVariable Long itemId, @RequestBody Cotacao.Dados d) {
        servico.incluirCotacao(id, itemId, d);
        return dto(servico.processo(id));
    }

    /** Preços escolhidos na busca automática: entram todos ou nenhum. */
    @PostMapping("/{id}/itens/{itemId}/cotacoes/lote")
    @ResponseStatus(HttpStatus.CREATED)
    ProcessoDto incluirCotacoes(@PathVariable Long id, @PathVariable Long itemId, @RequestBody List<Cotacao.Dados> escolhidos) {
        servico.incluirCotacoes(id, itemId, escolhidos);
        return dto(servico.processo(id));
    }

    /** Procura preços já pagos por outros órgãos. Consulta o Compras.gov.br, por isso fora da transação. */
    @GetMapping("/{id}/itens/{itemId}/precos-publicos")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    PesquisaPrecosService.Resultado precosPublicos(@PathVariable Long id, @PathVariable Long itemId,
            @RequestParam PesquisaPrecosService.Por por, @RequestParam String codigo,
            @RequestParam(defaultValue = "false") boolean brasil) {
        return precos.procurar(id, itemId, por, codigo, brasil);
    }

    @PutMapping("/{id}/itens/{itemId}/cotacoes/{cotacaoId}")
    ProcessoDto alterarCotacao(@PathVariable Long id, @PathVariable Long itemId, @PathVariable Long cotacaoId,
                               @RequestBody Cotacao.Dados d) {
        servico.alterarCotacao(id, itemId, cotacaoId, d);
        return dto(servico.processo(id));
    }

    @DeleteMapping("/{id}/itens/{itemId}/cotacoes/{cotacaoId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluirCotacao(@PathVariable Long id, @PathVariable Long itemId, @PathVariable Long cotacaoId) {
        servico.excluirCotacao(id, itemId, cotacaoId);
    }

    @PutMapping("/{id}/itens/{itemId}/calculo")
    ProcessoDto calculo(@PathVariable Long id, @PathVariable Long itemId, @RequestBody CalculoRequest r) {
        servico.definirCalculo(id, itemId, r.metodo(), r.justificativa());
        return dto(servico.processo(id));
    }

    @PutMapping("/{id}/itens/{itemId}/resultado")
    ProcessoDto resultado(@PathVariable Long id, @PathVariable Long itemId, @RequestBody ItemProcesso.DadosResultado d) {
        servico.registrarResultado(id, itemId, d);
        return dto(servico.processo(id));
    }

    // ---------- ETP e TR ----------

    private DocumentoDto dto(DocumentoPlanejamento d) {
        return DocumentoDto.de(d, servico.regrasDoDocumento(d));
    }

    @GetMapping("/{id}/documentos/{tipo}")
    DocumentoDto documento(@PathVariable Long id, @PathVariable TipoDocumento tipo) {
        return dto(servico.documento(id, tipo));
    }

    @PutMapping("/{id}/documentos/{tipo}")
    DocumentoDto salvarDocumento(@PathVariable Long id, @PathVariable TipoDocumento tipo, @RequestBody DocumentoRequest r) {
        return dto(servico.salvarDocumento(id, tipo, r.responsavel(), r.secoes()));
    }

    @PostMapping("/{id}/documentos/{tipo}/conclusao")
    DocumentoDto concluir(@PathVariable Long id, @PathVariable TipoDocumento tipo) {
        return dto(servico.concluirDocumento(id, tipo));
    }

    @PostMapping("/{id}/documentos/{tipo}/dispensa")
    DocumentoDto dispensar(@PathVariable Long id, @PathVariable TipoDocumento tipo, @RequestBody JustificativaRequest r) {
        return dto(servico.dispensarDocumento(id, tipo, r.justificativa()));
    }

    @PostMapping("/{id}/documentos/{tipo}/reabertura")
    DocumentoDto reabrirDocumento(@PathVariable Long id, @PathVariable TipoDocumento tipo) {
        return dto(servico.reabrirDocumento(id, tipo));
    }

    // ---------- Fases ----------

    @PostMapping("/{id}/fase")
    ProcessoDto avancar(@PathVariable Long id, @RequestBody FaseRequest r) {
        return dto(servico.avancar(id, r.fase(), r.data(), r.observacao()));
    }

    @PostMapping("/{id}/fase/volta")
    ProcessoDto voltar(@PathVariable Long id, @RequestBody FaseRequest r) {
        return dto(servico.voltar(id, r.fase(), r.observacao()));
    }

    @PostMapping("/{id}/suspensao")
    ProcessoDto suspender(@PathVariable Long id, @RequestBody MotivoRequest r) {
        return dto(servico.suspender(id, r.motivo()));
    }

    @PostMapping("/{id}/retomada")
    ProcessoDto retomar(@PathVariable Long id) {
        return dto(servico.retomar(id));
    }

    @PostMapping("/{id}/encerramento")
    ProcessoDto encerrar(@PathVariable Long id, @RequestBody EncerramentoRequest r) {
        return dto(servico.encerrar(id, r.situacao(), r.motivo(), r.data()));
    }

    // ---------- Arquivos, contratos e atas ----------

    private ArquivoDto arquivoDto(ArquivoProcesso a) {
        return new ArquivoDto(a.getId(), a.getTipoDocumento(), dominio.nome(Tabela.TIPO_DOCUMENTO, a.getTipoDocumento()),
                a.getTitulo(), a.getNomeArquivo(), a.getTamanho(), a.getPncpSequencial(), a.getPncpEnviadoEm(),
                a.getCriadoPor(), a.getCriadoEm());
    }

    @GetMapping("/{id}/arquivos")
    @Transactional(readOnly = true)
    List<ArquivoDto> arquivos(@PathVariable Long id) {
        return servico.arquivos(id).stream().map(this::arquivoDto).toList();
    }

    @PostMapping(path = "/{id}/arquivos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    ArquivoDto incluirArquivo(@PathVariable Long id, @RequestParam String titulo, @RequestParam Integer tipoDocumento,
                              @RequestPart("arquivo") MultipartFile arquivo) throws IOException {
        return arquivoDto(servico.incluirArquivo(id, tipoDocumento, titulo, arquivo.getOriginalFilename(), arquivo.getBytes()));
    }

    @GetMapping("/{id}/arquivos/{arquivoId}")
    @Transactional(readOnly = true)
    ResponseEntity<byte[]> baixar(@PathVariable Long id, @PathVariable Long arquivoId) {
        ArquivoProcesso a = servico.arquivo(id, arquivoId);
        return ArquivoGuardado.baixar(a.getNomeArquivo(), a.getTipoConteudo(), a.getConteudo());
    }

    @DeleteMapping("/{id}/arquivos/{arquivoId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluirArquivo(@PathVariable Long id, @PathVariable Long arquivoId) {
        servico.excluirArquivo(id, arquivoId);
    }

    @GetMapping("/{id}/instrumentos")
    @Transactional(readOnly = true)
    List<Instrumento> instrumentos(@PathVariable Long id) {
        return servico.instrumentos(id);
    }

    // ---------- PNCP ----------

    @GetMapping("/{id}/pncp")
    @Transactional(readOnly = true)
    List<PncpService.Operacao> previa(@PathVariable Long id) {
        return pncp.previaContratacao(id);
    }

    @PostMapping("/{id}/pncp")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    PncpService.Resultado enviar(@PathVariable Long id) {
        return pncp.enviarContratacao(id);
    }

    /** Só o Administrador Geral: exclui a contratação do PNCP. */
    @PostMapping("/{id}/pncp/exclusao")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    PncpService.Resultado excluirDoPncp(@PathVariable Long id) {
        return pncp.excluirContratacao(id);
    }

    /** Só o Administrador Geral: exclui um documento já publicado, do PNCP e do GRP. */
    @PostMapping("/{id}/pncp/arquivos/{arquivoId}/exclusao")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    PncpService.Resultado excluirArquivoDoPncp(@PathVariable Long id, @PathVariable Long arquivoId) {
        return pncp.excluirArquivo(id, arquivoId);
    }

    /** Só o Administrador Geral: acerta o que o GRP guarda sobre a publicação, sem enviar nada. */
    @PostMapping("/{id}/pncp/correcao")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void corrigirPncp(@PathVariable Long id, @RequestBody PncpController.CorrecaoRequest r) {
        pncp.corrigirContratacao(id, r.ano(), r.numero());
    }

    /** Resultado da conferência no portal de um envio que ficou sem confirmação. */
    @PostMapping("/{id}/pncp/envios/{envioId}/conferencia")
    PncpController.EnvioDto conferirEnvio(@PathVariable Long id, @PathVariable Long envioId,
                                          @RequestBody PncpController.ConferenciaRequest r) {
        return PncpController.EnvioDto.de(pncp.conferirEnvio(null, id, envioId, r.exigirRecebido(), r.ano(), r.numero()));
    }

    @GetMapping("/{id}/pncp/envios")
    @Transactional(readOnly = true)
    List<PncpController.EnvioDto> envios(@PathVariable Long id) {
        return pncp.envios(null, id).stream().map(PncpController.EnvioDto::de).toList();
    }
}
