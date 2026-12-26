package br.gov.sp.defensoria.grp.licitacoes.api;

import br.gov.sp.defensoria.grp.comum.UnidadeGestora;
import br.gov.sp.defensoria.grp.comum.Versao;
import br.gov.sp.defensoria.grp.licitacoes.aplicacao.CatalogoComprasService;
import br.gov.sp.defensoria.grp.licitacoes.aplicacao.CatalogoPdmService;
import br.gov.sp.defensoria.grp.licitacoes.aplicacao.DominioPncpService;
import br.gov.sp.defensoria.grp.licitacoes.aplicacao.DominioPncpService.Tabela;
import br.gov.sp.defensoria.grp.licitacoes.aplicacao.PlanejamentoService;
import br.gov.sp.defensoria.grp.licitacoes.aplicacao.PlanejamentoService.Decisao;
import br.gov.sp.defensoria.grp.licitacoes.aplicacao.PlanejamentoService.Execucao;
import br.gov.sp.defensoria.grp.licitacoes.aplicacao.PlanejamentoService.ExecucaoItem;
import br.gov.sp.defensoria.grp.licitacoes.aplicacao.PlanilhasPca;
import br.gov.sp.defensoria.grp.licitacoes.aplicacao.PncpService;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Demanda;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.Prioridade;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.SituacaoDemanda;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.SituacaoPca;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.SituacaoPncpItem;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.TipoItem;
import br.gov.sp.defensoria.grp.licitacoes.dominio.ItemDemanda;
import br.gov.sp.defensoria.grp.licitacoes.dominio.ItemPca;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Pca;
import br.gov.sp.defensoria.grp.licitacoes.dominio.ResponsavelDemanda;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.multipart.MultipartFile;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Módulo Plano de Contratações Anual: demandas das áreas e Unidades (DFD) e o plano de cada UG e ano. */
@RestController
@RequestMapping("/api/v1/pca")
@Transactional
class PlanejamentoController {

    record UgDto(Long id, String codigo, String nome, String sigla) {
        static UgDto de(UnidadeGestora u) {
            return new UgDto(u.getId(), u.getCodigo(), u.getNome(), u.getSigla());
        }
    }

    // ---------- Demandas ----------

    record ItemDemandaDto(Long id, int numero, TipoItem tipo, int categoriaPca, String categoria,
                          String classificacaoSuperiorCodigo, String classificacaoSuperiorNome, String pdmCodigo,
                          String pdmDescricao, String codigoCatalogo, String descricao,
                          String unidadeFornecimento, BigDecimal quantidade, BigDecimal valorUnitario, BigDecimal valorTotal) {
        static ItemDemandaDto de(ItemDemanda i, String categoria) {
            return new ItemDemandaDto(i.getId(), i.getNumero(), i.getTipo(), i.getCategoriaPca(), categoria,
                    i.getClassificacaoSuperiorCodigo(), i.getClassificacaoSuperiorNome(), i.getPdmCodigo(),
                    i.getPdmDescricao(), i.getCodigoCatalogo(), i.getDescricao(),
                    i.getUnidadeFornecimento(), i.getQuantidade(), i.getValorUnitario(), i.valorTotal());
        }
    }

    record AcompanhamentoDto(Instant em, String por, String texto) {
    }

    record RelacionamentoDto(Long id, String numeroAno, String objeto) {
        static RelacionamentoDto de(Demanda d) {
            return new RelacionamentoDto(d.getId(), d.numeroAno(), d.getObjeto());
        }
    }

    record DemandaDto(Long id, UgDto unidadeGestora, String uasg, int ano, int anoDocumento, int numero, String numeroAno,
                      String unidadeRequisitante, List<ResponsavelDemanda> responsaveis, String objeto,
                      String justificativa, String categoria,
                      LocalDate dataDesejada, Prioridade prioridade, String contratacaoVigente, SituacaoDemanda situacao,
                      Instant enviadaEm, Instant analisadaEm, String analisadaPor, String parecerAnalise,
                      BigDecimal valorTotal, List<ItemDemandaDto> itens, List<AcompanhamentoDto> acompanhamentos,
                      List<RelacionamentoDto> relacionadas, List<RelacionamentoDto> relacionadaPor, String criadoPor,
                      Instant criadoEm, String editadoPor, Versao versao) {
    }

    record DadosDemanda(Long unidadeGestoraId, Integer ano, String numeroDfd, String unidadeRequisitante,
                        List<ResponsavelDemanda> responsaveis, String objeto, String justificativa,
                        LocalDate dataDesejada, Prioridade prioridade, String contratacaoVigente,
                        List<Long> relacionadas, List<ItemDemanda.Dados> itens) {
        Demanda.Dados dados() {
            return new Demanda.Dados(unidadeGestoraId, ano, numeroDfd, unidadeRequisitante, responsaveis, objeto,
                    justificativa, dataDesejada, prioridade, contratacaoVigente, relacionadas);
        }
    }

    record AcompanhamentoRequest(String texto) {
    }

    record AnaliseRequest(Decisao decisao, String parecer) {
    }

    // ---------- PCA ----------

    record ResumoPcaDto(Long id, UgDto unidadeGestora, int ano, SituacaoPca situacao, LocalDate dataAprovacao,
                        String atoAprovacao, String autoridadeAprovacao, Integer pncpSequencial, Instant pncpEnviadoEm, int itens,
                        BigDecimal valorTotal, BigDecimal valorExercicio, boolean pncpPendente) {
    }

    record ItemPcaDto(Long id, int numeroItem, Long demandaId, String demanda, int categoriaPca, String categoria,
                      int catalogo, TipoItem tipo, String titulo, String classificacaoSuperiorCodigo, String classificacaoSuperiorNome,
                      String pdmCodigo, String pdmDescricao, String codigoItem, String descricao,
                      String unidadeFornecimento, BigDecimal quantidade, BigDecimal valorUnitario, BigDecimal valorTotal,
                      BigDecimal valorOrcamentoExercicio, LocalDate dataDesejada, String unidadeRequisitante,
                      String grupoContratacaoCodigo, String grupoContratacaoNome, boolean excluido,
                      String justificativaAlteracao, SituacaoPncpItem pncpSituacao, Execucao execucao,
                      List<String> processos, List<String> pendencias, Versao versao) {
    }

    record CategoriaDto(int categoria, String nome, int itens, BigDecimal valor) {
    }

    record PcaDto(ResumoPcaDto resumo, String observacao, String aprovadoPor, String motivoReabertura,
                  String reabertoPor, Instant reabertoEm, List<ItemPcaDto> itens,
                  List<CategoriaDto> porCategoria, Map<Execucao, Integer> porExecucao, List<String> pendencias, Versao versao) {
    }

    record NovoPcaRequest(Long unidadeGestoraId, Integer ano) {
    }

    record AprovacaoRequest(LocalDate data, String ato, String autoridade) {
    }

    record ObservacaoRequest(String observacao) {
    }

    record ItemDisponivelDto(Long id, int pcaAno, int numeroItem, String descricao, TipoItem tipo, String categoria,
                             BigDecimal quantidade, String unidadeFornecimento, BigDecimal valorTotal,
                             String unidadeRequisitante, Execucao execucao) {
    }

    private final PlanejamentoService servico;
    private final DominioPncpService dominio;
    private final PncpService pncp;
    private final CatalogoComprasService catalogo;
    private final CatalogoPdmService pdms;

    PlanejamentoController(PlanejamentoService servico, DominioPncpService dominio, PncpService pncp,
                           CatalogoComprasService catalogo, CatalogoPdmService pdms) {
        this.pdms = pdms;
        this.catalogo = catalogo;
        this.servico = servico;
        this.dominio = dominio;
        this.pncp = pncp;
    }

    private DemandaDto dto(Demanda d) {
        return dto(d, servico.uasgs());
    }

    private DemandaDto dto(Demanda d, Map<Long, String> uasgs) {
        return new DemandaDto(d.getId(), UgDto.de(d.getUnidadeGestora()), uasgs.get(d.getUnidadeGestora().getId()),
                d.getAno(), d.getAnoDocumento(), d.getNumero(), d.numeroAno(), d.getUnidadeRequisitante(),
                List.copyOf(d.getResponsaveis()), d.getObjeto(), d.getJustificativa(),
                d.getItens().stream().map(i -> dominio.nome(Tabela.CATEGORIA_ITEM_PCA, i.getCategoriaPca())).distinct()
                        .collect(Collectors.joining(", ")), d.getDataDesejada(), d.getPrioridade(),
                d.getContratacaoVigente(), d.getSituacao(), d.getEnviadaEm(), d.getAnalisadaEm(), d.getAnalisadaPor(),
                d.getParecerAnalise(), d.valorTotal(), d.getItens().stream()
                        .map(i -> ItemDemandaDto.de(i, dominio.nome(Tabela.CATEGORIA_ITEM_PCA, i.getCategoriaPca()))).toList(),
                d.getAcompanhamentos().stream()
                        .map(a -> new AcompanhamentoDto(a.getCriadoEm(), a.getCriadoPor(), a.getTexto())).toList(),
                d.getRelacionadas().stream().map(RelacionamentoDto::de).toList(),
                d.getRelacionadaPor().stream().map(RelacionamentoDto::de).toList(),
                d.getCriadoPor(), d.getCriadoEm(), d.getAlteradoPor() != null ? d.getAlteradoPor() : d.getCriadoPor(), Versao.de(d));
    }

    @GetMapping("/demandas")
    @Transactional(readOnly = true)
    List<DemandaDto> demandas(@RequestParam(required = false) Integer ano) {
        Map<Long, String> uasgs = servico.uasgs();
        return servico.demandas(ano).stream().map(d -> dto(d, uasgs)).toList();
    }

    private static ResponseEntity<byte[]> xlsx(String nome, byte[] conteudo) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(nome, StandardCharsets.UTF_8).build().toString())
                .contentType(MediaType.parseMediaType(PlanilhasPca.XLSX))
                .body(conteudo);
    }

    @GetMapping("/demandas/planilha")
    ResponseEntity<byte[]> planilhaDemandas(@RequestParam(required = false) Integer ano,
                                            @RequestParam(required = false) Long unidadeGestoraId,
                                            @RequestParam(required = false) SituacaoDemanda situacao) {
        return xlsx("demandas-pca" + (ano == null ? "" : "-" + ano) + ".xlsx",
                servico.planilhaDemandas(ano, unidadeGestoraId, situacao));
    }

    @GetMapping("/demandas/planilha-modelo")
    ResponseEntity<byte[]> modeloDemandas(@RequestParam(required = false) Integer ano) {
        return xlsx("modelo-demandas-pca.xlsx", servico.modeloDemandas(ano));
    }

    record ImportacaoDto(List<DemandaDto> criadas, List<String> erros) {
    }

    /** Importa demandas da planilha modelo; com erro, nada é gravado e volta a lista de linhas a corrigir. */
    @PostMapping(path = "/demandas/importacao", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    ImportacaoDto importarDemandas(@RequestParam Long unidadeGestoraId, @RequestParam Integer ano,
                                   @RequestParam(defaultValue = "false") boolean enviar,
                                   @RequestPart("arquivo") MultipartFile arquivo) throws IOException {
        PlanejamentoService.Importacao r = servico.importarDemandas(unidadeGestoraId, ano, arquivo.getBytes(), enviar);
        return new ImportacaoDto(r.criadas().stream().map(this::dto).toList(), r.erros());
    }

    @GetMapping("/demandas/{id}")
    @Transactional(readOnly = true)
    DemandaDto demanda(@PathVariable Long id) {
        return dto(servico.demanda(id));
    }

    @PostMapping("/demandas")
    @ResponseStatus(HttpStatus.CREATED)
    DemandaDto incluirDemanda(@RequestBody DadosDemanda r) {
        return dto(servico.salvarDemanda(null, r.dados(), r.itens()));
    }

    @PutMapping("/demandas/{id}")
    DemandaDto alterarDemanda(@PathVariable Long id, @RequestBody DadosDemanda r) {
        return dto(servico.salvarDemanda(id, r.dados(), r.itens()));
    }

    @DeleteMapping("/demandas/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluirDemanda(@PathVariable Long id) {
        servico.excluirDemanda(id);
    }

    @PostMapping("/demandas/{id}/envio")
    DemandaDto enviarDemanda(@PathVariable Long id) {
        return dto(servico.enviarDemanda(id));
    }

    @PostMapping("/demandas/{id}/analise")
    DemandaDto analisar(@PathVariable Long id, @RequestBody AnaliseRequest r) {
        return dto(servico.analisarDemanda(id, r.decisao(), r.parecer()));
    }

    /** Anotação no acompanhamento do DFD (em qualquer situação). */
    @PostMapping("/demandas/{id}/acompanhamentos")
    DemandaDto acompanhar(@PathVariable Long id, @RequestBody AcompanhamentoRequest r) {
        return dto(servico.acompanharDemanda(id, r.texto()));
    }

    // ---------- Classes e grupos do Compras.gov.br ----------

    @GetMapping("/catalogo")
    @Transactional(readOnly = true)
    List<CatalogoComprasService.Classe> catalogo() {
        return catalogo.classes();
    }

    @PostMapping("/catalogo")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    Map<TipoItem, Integer> atualizarCatalogo() {
        return catalogo.atualizar();
    }

    /** Pesquisa de PDM pelo código ou por palavras do nome; os da classe informada vêm primeiro. */
    @GetMapping("/catalogo/pdm")
    List<CatalogoPdmService.Pdm> pesquisarPdm(@RequestParam(required = false) String busca,
                                              @RequestParam(required = false) String classe) {
        return pdms.pesquisar(busca, classe);
    }

    @GetMapping("/catalogo/pdm/situacao")
    CatalogoPdmService.Situacao situacaoPdm() {
        return pdms.situacao();
    }

    @PostMapping("/catalogo/pdm")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    CatalogoPdmService.Situacao atualizarPdm() {
        return pdms.atualizar();
    }

    // ---------- PCA ----------

    private ResumoPcaDto resumo(Pca p, List<ItemPca> itens) {
        List<ItemPca> ativos = itens.stream().filter(i -> !i.isExcluido()).toList();
        return new ResumoPcaDto(p.getId(), UgDto.de(p.getUnidadeGestora()), p.getAno(), p.getSituacao(),
                p.getDataAprovacao(), p.getAtoAprovacao(), p.getAutoridadeAprovacao(), p.getPncpSequencial(), p.getPncpEnviadoEm(), ativos.size(),
                ativos.stream().map(ItemPca::getValorTotal).reduce(BigDecimal.ZERO, BigDecimal::add),
                ativos.stream().map(ItemPca::getValorOrcamentoExercicio).reduce(BigDecimal.ZERO, BigDecimal::add),
                pncp.pcaPendente(p));
    }

    private PcaDto dto(Pca p) {
        List<ItemPca> itens = servico.itensDoPca(p.getId());
        Map<Long, ExecucaoItem> exec = servico.execucao(itens);
        List<ItemPcaDto> lista = itens.stream().map(i -> {
            ExecucaoItem e = exec.get(i.getId());
            return new ItemPcaDto(i.getId(), i.getNumeroItem(), i.getDemanda() == null ? null : i.getDemanda().getId(),
                    i.getDemanda() == null ? null : i.getDemanda().numeroAno(), i.getCategoriaPca(),
                    dominio.nome(Tabela.CATEGORIA_ITEM_PCA, i.getCategoriaPca()), i.getCatalogo(), i.getTipo(), i.titulo(),
                    i.getClassificacaoSuperiorCodigo(), i.getClassificacaoSuperiorNome(), i.getPdmCodigo(),
                    i.getPdmDescricao(), i.getCodigoItem(), i.getDescricao(), i.getUnidadeFornecimento(),
                    i.getQuantidade(), i.getValorUnitario(), i.getValorTotal(), i.getValorOrcamentoExercicio(),
                    i.getDataDesejada(), i.getUnidadeRequisitante(), i.getGrupoContratacaoCodigo(),
                    i.getGrupoContratacaoNome(), i.isExcluido(), i.getJustificativaAlteracao(), i.getPncpSituacao(),
                    e == null ? Execucao.NAO_INICIADO : e.execucao(), e == null ? List.of() : e.processos(),
                    i.pendencias(), Versao.de(i));
        }).toList();
        Map<Integer, List<ItemPca>> grupos = itens.stream().filter(i -> !i.isExcluido())
                .collect(Collectors.groupingBy(ItemPca::getCategoriaPca, java.util.TreeMap::new, Collectors.toList()));
        List<CategoriaDto> porCategoria = grupos.entrySet().stream().map(g -> new CategoriaDto(g.getKey(),
                dominio.nome(Tabela.CATEGORIA_ITEM_PCA, g.getKey()), g.getValue().size(),
                g.getValue().stream().map(ItemPca::getValorTotal).reduce(BigDecimal.ZERO, BigDecimal::add))).toList();
        Map<Execucao, Integer> porExecucao = new LinkedHashMap<>();
        Arrays.stream(Execucao.values()).forEach(x -> porExecucao.put(x, 0));
        lista.stream().filter(i -> !i.excluido()).forEach(i -> porExecucao.merge(i.execucao(), 1, Integer::sum));
        return new PcaDto(resumo(p, itens), p.getObservacao(), p.getAprovadoPor(), p.getMotivoReabertura(),
                p.getReabertoPor(), p.getReabertoEm(), lista, porCategoria, porExecucao,
                servico.pendenciasParaPncp(p, itens), Versao.de(p));
    }

    @GetMapping("/planos")
    @Transactional(readOnly = true)
    List<ResumoPcaDto> pcas() {
        return servico.pcas().stream().map(p -> resumo(p, servico.itensDoPca(p.getId()))).toList();
    }

    @PostMapping("/planos")
    @ResponseStatus(HttpStatus.CREATED)
    PcaDto criarPca(@RequestBody NovoPcaRequest r) {
        return dto(servico.criarPca(r.unidadeGestoraId(), r.ano()));
    }

    @GetMapping("/planos/{id}")
    @Transactional(readOnly = true)
    PcaDto pca(@PathVariable Long id) {
        return dto(servico.pca(id));
    }

    @GetMapping("/planos/{id}/planilha")
    ResponseEntity<byte[]> planilhaPca(@PathVariable Long id) {
        Pca p = servico.pca(id);
        return xlsx("pca-" + p.getAno() + "-" + p.getUnidadeGestora().getCodigo() + ".xlsx", servico.planilhaPca(id));
    }

    @PutMapping("/planos/{id}")
    PcaDto alterarPca(@PathVariable Long id, @RequestBody ObservacaoRequest r) {
        return dto(servico.alterarPca(id, r.observacao()));
    }

    @PostMapping("/planos/{id}/itens")
    @ResponseStatus(HttpStatus.CREATED)
    PcaDto incluirItem(@PathVariable Long id, @RequestBody ItemPca.Dados d) {
        servico.salvarItemPca(id, null, d);
        return dto(servico.pca(id));
    }

    @PutMapping("/planos/{id}/itens/{itemId}")
    PcaDto alterarItem(@PathVariable Long id, @PathVariable Long itemId, @RequestBody ItemPca.Dados d) {
        servico.salvarItemPca(id, itemId, d);
        return dto(servico.pca(id));
    }

    @DeleteMapping("/planos/{id}/itens/{itemId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluirItem(@PathVariable Long id, @PathVariable Long itemId,
                     @RequestParam(required = false) String justificativa) {
        servico.excluirItemPca(id, itemId, justificativa);
    }

    @PostMapping("/planos/{id}/aprovacao")
    PcaDto aprovar(@PathVariable Long id, @RequestBody AprovacaoRequest r) {
        return dto(servico.aprovarPca(id, r.data(), r.ato(), r.autoridade()));
    }

    @PostMapping("/planos/{id}/reabertura")
    PcaDto reabrir(@PathVariable Long id) {
        return dto(servico.reabrirPca(id));
    }

    record MotivoRequest(String motivo) {
    }

    /** PCA já publicado no PNCP: só o Administrador ou o perfil Master (tarefa "Reabrir PCA publicado"). */
    @PostMapping("/planos/{id}/reabertura-publicado")
    PcaDto reabrirPublicado(@PathVariable Long id, @RequestBody MotivoRequest r) {
        return dto(servico.reabrirPcaPublicado(id, r.motivo()));
    }

    // ---------- PNCP ----------

    @GetMapping("/planos/{id}/pncp")
    @Transactional(readOnly = true)
    List<PncpService.Operacao> previaPncp(@PathVariable Long id) {
        return pncp.previaPca(id);
    }

    @PostMapping("/planos/{id}/pncp")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    PncpService.Resultado enviarPncp(@PathVariable Long id) {
        return pncp.enviarPca(id);
    }

    /** Só o Administrador Geral: exclui o PCA do PNCP. */
    @PostMapping("/planos/{id}/pncp/exclusao")
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    PncpService.Resultado excluirDoPncp(@PathVariable Long id) {
        return pncp.excluirPca(id);
    }

    /** Só o Administrador Geral: acerta o que o GRP guarda sobre a publicação, sem enviar nada. */
    @PostMapping("/planos/{id}/pncp/correcao")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void corrigirPncp(@PathVariable Long id, @RequestBody PncpController.CorrecaoRequest r) {
        pncp.corrigirPca(id, r.numero());
    }

    /** Resultado da conferência no portal de um envio que ficou sem confirmação. */
    @PostMapping("/planos/{id}/pncp/envios/{envioId}/conferencia")
    PncpController.EnvioDto conferirEnvio(@PathVariable Long id, @PathVariable Long envioId,
                                          @RequestBody PncpController.ConferenciaRequest r) {
        return PncpController.EnvioDto.de(pncp.conferirEnvio(id, null, envioId, r.exigirRecebido(), r.ano(), r.numero()));
    }

    @GetMapping("/planos/{id}/pncp/envios")
    @Transactional(readOnly = true)
    List<PncpController.EnvioDto> enviosPncp(@PathVariable Long id) {
        return pncp.envios(id, null).stream().map(PncpController.EnvioDto::de).toList();
    }

    /** Itens dos PCAs da UG que ainda podem entrar num processo de contratação. */
    @GetMapping("/itens-disponiveis")
    @Transactional(readOnly = true)
    List<ItemDisponivelDto> itensDisponiveis(@RequestParam Long unidadeGestoraId) {
        List<ItemPca> itens = servico.pcas().stream().filter(p -> p.getUnidadeGestora().getId().equals(unidadeGestoraId))
                .flatMap(p -> servico.itensDoPca(p.getId()).stream()).filter(i -> !i.isExcluido()).toList();
        Map<Long, ExecucaoItem> exec = servico.execucao(itens);
        Map<Long, ItemPca> porId = itens.stream().collect(Collectors.toMap(ItemPca::getId, Function.identity()));
        return porId.values().stream()
                .filter(i -> exec.get(i.getId()).execucao() == Execucao.NAO_INICIADO
                        || exec.get(i.getId()).execucao() == Execucao.NAO_CONTRATADO)
                .sorted(java.util.Comparator.comparing((ItemPca i) -> -i.getPca().getAno()).thenComparing(ItemPca::getNumeroItem))
                .map(i -> new ItemDisponivelDto(i.getId(), i.getPca().getAno(), i.getNumeroItem(), i.titulo(), i.getTipo(),
                        dominio.nome(Tabela.CATEGORIA_ITEM_PCA, i.getCategoriaPca()), i.getQuantidade(),
                        i.getUnidadeFornecimento(), i.getValorTotal(), i.getUnidadeRequisitante(), exec.get(i.getId()).execucao()))
                .toList();
    }
}
