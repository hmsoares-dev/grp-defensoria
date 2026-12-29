package br.gov.sp.defensoria.grp.contratos.api;

import br.gov.sp.defensoria.grp.comum.Versao;
import br.gov.sp.defensoria.grp.comum.api.ArquivoGuardado;
import br.gov.sp.defensoria.grp.contratos.aplicacao.ContratosService;
import br.gov.sp.defensoria.grp.contratos.aplicacao.ContratosService.DadosContrato;
import br.gov.sp.defensoria.grp.contratos.aplicacao.ContratosService.DadosResponsavel;
import br.gov.sp.defensoria.grp.contratos.aplicacao.ContratosService.DadosAditivo;
import br.gov.sp.defensoria.grp.contratos.dominio.Aditivo;
import br.gov.sp.defensoria.grp.contratos.dominio.AlertaVencimento;
import br.gov.sp.defensoria.grp.contratos.dominio.FaixasVencimento;
import br.gov.sp.defensoria.grp.contratos.dominio.Anexo;
import br.gov.sp.defensoria.grp.contratos.dominio.ProcessoAdministrativo;
import br.gov.sp.defensoria.grp.contratos.dominio.Contrato;
import br.gov.sp.defensoria.grp.contratos.dominio.EspecieAditivo;
import br.gov.sp.defensoria.grp.contratos.dominio.FormaContratacao;
import br.gov.sp.defensoria.grp.contratos.dominio.Fornecedor;
import br.gov.sp.defensoria.grp.contratos.dominio.GarantiaVigente;
import br.gov.sp.defensoria.grp.contratos.dominio.ItemApoio;
import br.gov.sp.defensoria.grp.contratos.dominio.PapelResponsavel;
import br.gov.sp.defensoria.grp.contratos.dominio.Responsavel;
import br.gov.sp.defensoria.grp.contratos.dominio.SituacaoContrato;
import br.gov.sp.defensoria.grp.contratos.dominio.UnidadePrazo;
import br.gov.sp.defensoria.grp.contratos.infra.ContratoFiltros;
import br.gov.sp.defensoria.grp.orcamento.OrcamentoParaContratos.NaturezaDespesa;
import br.gov.sp.defensoria.grp.unidades.UnidadesDaDefensoria;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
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

/** Contratos: pesquisa com aviso de vencimento, cadastro, gestores/fiscais e anexos. */
@RestController
@RequestMapping("/api/v1")
class ContratoController {

    private final ContratosService servico;
    private final UnidadesDaDefensoria unidades;

    ContratoController(ContratosService servico, UnidadesDaDefensoria unidades) {
        this.unidades = unidades;
        this.servico = servico;
    }

    record Ref(Long id, String descricao) {
        static Ref de(ItemApoio i) {
            return i == null ? null : new Ref(i.getId(), i.getDescricao());
        }
    }

    record UnidadeRef(Long id, String codigo, String nome) {
    }

    record NaturezaRef(Long id, String codigo, String descricao) {
        static NaturezaRef de(NaturezaDespesa n) {
            return n == null ? null : new NaturezaRef(n.id(), n.codigo(), n.descricao());
        }
    }

    record FornecedorRef(Long id, String documento, String nome) {
        static FornecedorRef de(Fornecedor f) {
            return new FornecedorRef(f.getId(), f.getDocumento(), f.getNome());
        }
    }

    /**
     * Garantia que o contrato tem hoje, somando a do contrato e as dos aditivos. {@code terminaAntesDoContrato}: a
     * validade acaba antes do fim da vigência atualizada.
     */
    record GarantiaDto(LocalDate validade, Long diasParaVencimento, AlertaVencimento alerta,
                       boolean terminaAntesDoContrato) {
        static GarantiaDto de(Contrato c, GarantiaVigente g, LocalDate hoje, FaixasVencimento faixas) {
            if (g == null) {
                return null;
            }
            Long dias = g.diasParaVencimento(hoje);
            return new GarantiaDto(g.validade(), dias, dias == null ? null : faixas.alerta(c.getSituacao().vigente(), dias),
                    g.terminaAntesDe(c.getDataFinalAtual()));
        }
    }

    // ---------- Pesquisa ----------

    record ContratoResumoDto(Long id, UnidadeRef unidadeGestora, String numeroFormatado, int numero, int ano,
                             String processoAdministrativo, List<FornecedorRef> fornecedores, Ref classificacao,
                             SituacaoContrato situacao, String objeto, BigDecimal valorOriginal,
                             BigDecimal valorAtual, LocalDate dataInicioVigencia, LocalDate dataFinal,
                             LocalDate dataFinalAtual, long diasParaVencimento,
                             AlertaVencimento alerta, GarantiaDto garantia, List<Ref> centrosCusto, Instant alteradoEm, String alteradoPor) {
    }

    private List<ContratoResumoDto> resumos(List<Contrato> lista) {
        LocalDate hoje = servico.hoje();
        FaixasVencimento faixas = servico.faixasVencimento();
        FaixasVencimento faixasGarantia = servico.faixasGarantia();
        Map<Long, GarantiaVigente> garantias = servico.garantias(lista);
        return lista.stream().map(c -> resumo(c, hoje, faixas,
                GarantiaDto.de(c, garantias.get(c.getId()), hoje, faixasGarantia))).toList();
    }

    private ContratoResumoDto resumo(Contrato c, LocalDate hoje, FaixasVencimento faixas, GarantiaDto garantia) {
        long dias = c.diasParaVencimento(hoje);
        var ug = c.getUnidadeGestora();
        return new ContratoResumoDto(c.getId(), new UnidadeRef(ug.getId(), ug.getCodigo(), ug.getNome()),
                c.numeroFormatado(), c.getNumero(), c.getAno(), c.getProcessoAdministrativo(),
                c.getFornecedores().stream().map(FornecedorRef::de).sorted(Comparator.comparing(FornecedorRef::nome)).toList(),
                Ref.de(c.getClassificacao()), c.getSituacao(), c.getObjeto(), c.getValorOriginal(),
                c.getValorAtual(), c.getDataInicioVigencia(), c.getDataFinal(), c.getDataFinalAtual(), dias,
                faixas.alerta(c.getSituacao().vigente(), dias), garantia,
                c.getCentrosCusto().stream().map(Ref::de).sorted(Comparator.comparing(Ref::descricao)).toList(),
                c.getAlteradoEm() != null ? c.getAlteradoEm() : c.getCriadoEm(),
                c.getAlteradoPor() != null ? c.getAlteradoPor() : c.getCriadoPor());
    }

    @GetMapping("/contratos")
    @Transactional(readOnly = true)
    List<ContratoResumoDto> pesquisar(@RequestParam(required = false) Long unidadeGestoraId,
                                      @RequestParam(required = false) String fornecedor,
                                      @RequestParam(required = false) Integer numero,
                                      @RequestParam(required = false) Integer ano,
                                      @RequestParam(required = false) String processo,
                                      @RequestParam(required = false) List<SituacaoContrato> situacao,
                                      @RequestParam(required = false) Long classificacaoId,
                                      @RequestParam(required = false) Long modalidadeId,
                                      @RequestParam(required = false) Long centroCustoId,
                                      @RequestParam(required = false) Long naturezaDespesaId,
                                      @RequestParam(required = false) Integer mesReajuste,
                                      @RequestParam(required = false) Integer vencendoEmDias,
                                      @RequestParam(required = false) Boolean vencidos,
                                      @RequestParam(required = false) FiltroGarantia garantia,
                                      @RequestParam(required = false) Integer garantiaVencendoEmDias) {
        var filtros = new ContratoFiltros(unidadeGestoraId, fornecedor, numero, ano, processo, situacao,
                classificacaoId, modalidadeId, centroCustoId, naturezaDespesaId, mesReajuste, vencendoEmDias, vencidos);
        return resumos(servico.pesquisar(filtros)).stream()
                .filter(r -> garantia == null || garantia.aceita(r.garantia()))
                .filter(r -> garantiaVencendoEmDias == null || FiltroGarantia.venceEm(r.garantia(), garantiaVencendoEmDias))
                .toList();
    }

    /** Filtro da pesquisa pela garantia que o contrato tem hoje. */
    enum FiltroGarantia {
        VENCIDA, SEM_VALIDADE, TERMINA_ANTES_DO_CONTRATO;

        boolean aceita(GarantiaDto g) {
            return g != null && switch (this) {
                case VENCIDA -> g.diasParaVencimento() != null && g.diasParaVencimento() < 0;
                case SEM_VALIDADE -> g.validade() == null;
                case TERMINA_ANTES_DO_CONTRATO -> g.terminaAntesDoContrato();
            };
        }

        static boolean venceEm(GarantiaDto g, int dias) {
            return g != null && g.diasParaVencimento() != null && g.diasParaVencimento() >= 0
                    && g.diasParaVencimento() <= dias;
        }
    }

    /** Resumo para a tela inicial: quantos contratos vigentes em cada faixa de aviso e os próximos a vencer. */
    record VencimentosDto(Map<AlertaVencimento, Long> porFaixa, List<ContratoResumoDto> proximos) {
    }

    @GetMapping("/contratos/vencimentos")
    @Transactional(readOnly = true)
    VencimentosDto vencimentos() {
        List<ContratoResumoDto> comAlerta = vigentes().stream().filter(r -> r.alerta() != null).toList();
        return new VencimentosDto(porFaixa(comAlerta, ContratoResumoDto::alerta),
                comAlerta.stream().filter(r -> r.alerta() != AlertaVencimento.VENCIDO).limit(5).toList());
    }

    /**
     * O mesmo para a garantia dos contratos vigentes. Aqui a garantia vencida vem na lista, e primeiro: o contrato
     * continua em execução sem cobertura. {@code semValidade}: têm garantia, mas sem data para avisar.
     */
    record VencimentosGarantiaDto(Map<AlertaVencimento, Long> porFaixa, List<ContratoResumoDto> proximos,
                                  long semValidade) {
    }

    @GetMapping("/contratos/vencimentos-garantia")
    @Transactional(readOnly = true)
    VencimentosGarantiaDto vencimentosGarantia() {
        List<ContratoResumoDto> comGarantia = vigentes().stream().filter(r -> r.garantia() != null).toList();
        List<ContratoResumoDto> comAlerta = comGarantia.stream().filter(r -> r.garantia().alerta() != null)
                .sorted(Comparator.comparing(r -> r.garantia().validade())).toList();
        return new VencimentosGarantiaDto(porFaixa(comAlerta, r -> r.garantia().alerta()),
                comAlerta.stream().limit(5).toList(),
                comGarantia.stream().filter(r -> r.garantia().validade() == null).count());
    }

    private List<ContratoResumoDto> vigentes() {
        return resumos(servico.pesquisar(new ContratoFiltros(null, null, null, null, null,
                List.of(SituacaoContrato.AGUARDANDO_ORDEM_SERVICO, SituacaoContrato.EM_EXECUCAO),
                null, null, null, null, null, null, null)));
    }

    private static Map<AlertaVencimento, Long> porFaixa(List<ContratoResumoDto> lista,
                                                        Function<ContratoResumoDto, AlertaVencimento> alerta) {
        Map<AlertaVencimento, Long> porFaixa = new EnumMap<>(AlertaVencimento.class);
        for (AlertaVencimento a : AlertaVencimento.values()) {
            porFaixa.put(a, lista.stream().filter(r -> alerta.apply(r) == a).count());
        }
        return porFaixa;
    }

    // ---------- Cadastro ----------

    record ContratoDto(Long id, UnidadeRef unidadeGestora, String numeroFormatado, int numero, int ano,
                       String processoAdministrativo,
                       SituacaoContrato situacao, String objeto, String justificativa, NaturezaRef naturezaDespesa,
                       Ref classificacao, boolean rateioCentrosCusto, FormaContratacao formaContratacao,
                       Ref modalidade, String numeroLicitacao, Ref fundamentacao, Ref dispositivoLegal,
                       BigDecimal valorOriginal, BigDecimal valorAtual, String assinadoPor, LocalDate dataAssinatura,
                       LocalDate dataPublicacao, LocalDate dataInicioVigencia, LocalDate dataOrdemServico,
                       int prazoVigencia, UnidadePrazo unidadePrazo, LocalDate dataFinal, LocalDate dataFinalAtual,
                       long diasParaVencimento,
                       AlertaVencimento alerta, boolean comReajuste, Ref indiceReajuste, Integer mesReajuste,
                       LocalDate dataReajuste, boolean reforma, boolean comGarantia, BigDecimal garantiaPercentual,
                       Ref garantiaModalidade, LocalDate garantiaDataRecebimento, LocalDate garantiaDataValidade,
                       boolean garantiaComDevolucao, LocalDate garantiaDataDevolucao, GarantiaDto garantia, List<FornecedorRef> fornecedores, List<Ref> centrosCusto, Instant criadoEm, String criadoPor,
                       Instant alteradoEm, String alteradoPor, Versao versao) {
    }

    private ContratoDto dto(Contrato c) {
        long dias = c.diasParaVencimento(servico.hoje());
        var ug = c.getUnidadeGestora();
        NaturezaDespesa natureza = c.getNaturezaDespesaId() == null ? null
                : servico.naturezas(List.of(c)).get(c.getNaturezaDespesaId());
        return new ContratoDto(c.getId(), new UnidadeRef(ug.getId(), ug.getCodigo(), ug.getNome()), c.numeroFormatado(),
                c.getNumero(), c.getAno(), c.getProcessoAdministrativo(), c.getSituacao(), c.getObjeto(), c.getJustificativa(),
                NaturezaRef.de(natureza), Ref.de(c.getClassificacao()), c.isRateioCentrosCusto(),
                c.getFormaContratacao(), Ref.de(c.getModalidade()), c.getNumeroLicitacao(),
                Ref.de(c.getFundamentacao()), Ref.de(c.getDispositivoLegal()), c.getValorOriginal(),
                c.getValorAtual(), c.getAssinadoPor(), c.getDataAssinatura(), c.getDataPublicacao(),
                c.getDataInicioVigencia(), c.getDataOrdemServico(), c.getPrazoVigencia(), c.getUnidadePrazo(),
                c.getDataFinal(), c.getDataFinalAtual(), dias,
                servico.faixasVencimento().alerta(c.getSituacao().vigente(), dias), c.isComReajuste(), Ref.de(c.getIndiceReajuste()),
                c.getMesReajuste() == null ? null : c.getMesReajuste().intValue(), c.getDataReajuste(),
                c.isReforma(), c.isComGarantia(), c.getGarantiaPercentual(), Ref.de(c.getGarantiaModalidade()),
                c.getGarantiaDataRecebimento(), c.getGarantiaDataValidade(), c.isGarantiaComDevolucao(), c.getGarantiaDataDevolucao(),
                GarantiaDto.de(c, servico.garantias(List.of(c)).get(c.getId()), servico.hoje(), servico.faixasGarantia()),
                c.getFornecedores().stream().map(FornecedorRef::de).sorted(Comparator.comparing(FornecedorRef::nome)).toList(),
                c.getCentrosCusto().stream().map(Ref::de).sorted(Comparator.comparing(Ref::descricao)).toList(),
                c.getCriadoEm(), c.getCriadoPor(), c.getAlteradoEm(), c.getAlteradoPor(), Versao.de(c));
    }

    record ContratoRequest(
            @NotNull(message = "Informe a Unidade Gestora") Long unidadeGestoraId,
            @NotNull(message = "Informe o número") @Min(value = 1, message = "Número inválido") Integer numero,
            @NotNull(message = "Informe o ano") @Min(value = 1990, message = "Ano inválido")
            @Max(value = 2100, message = "Ano inválido") Integer ano,
            @NotBlank(message = "Informe o processo administrativo")
            @Pattern(regexp = ProcessoAdministrativo.PADRAO, message = "Use o formato AAAA/NNNNNNN (ex.: 2026/0014587)")
            String processoAdministrativo,
            @NotNull(message = "Informe o status") SituacaoContrato situacao,
            @NotBlank(message = "Informe o objeto") @Size(max = 2000, message = "No máximo 2000 caracteres") String objeto,
            @Size(max = 2000, message = "No máximo 2000 caracteres") String justificativa,
            Long naturezaDespesaId,
            Long classificacaoId,
            Boolean rateioCentrosCusto,
            @NotNull(message = "Informe a forma de contratação") FormaContratacao formaContratacao,
            Long modalidadeId,
            @Size(max = 30, message = "No máximo 30 caracteres") String numeroLicitacao,
            Long fundamentacaoId,
            Long dispositivoLegalId,
            @NotNull(message = "Informe o valor original")
            @DecimalMin(value = "0.00", message = "O valor não pode ser negativo")
            @Digits(integer = 13, fraction = 2, message = "Valor com no máximo 2 casas decimais") BigDecimal valorOriginal,
            @Size(max = 200, message = "No máximo 200 caracteres") String assinadoPor,
            LocalDate dataAssinatura,
            LocalDate dataPublicacao,
            @NotNull(message = "Informe o início da vigência") LocalDate dataInicioVigencia,
            LocalDate dataOrdemServico,
            @NotNull(message = "Informe o prazo de vigência") @Min(value = 1, message = "Prazo inválido")
            @Max(value = 36500, message = "Prazo inválido") Integer prazoVigencia,
            @NotNull(message = "Informe se o prazo é em dias ou meses") UnidadePrazo unidadePrazo,
            Boolean comReajuste,
            Long indiceReajusteId,
            @Min(value = 1, message = "Mês inválido") @Max(value = 12, message = "Mês inválido") Integer mesReajuste,
            LocalDate dataReajuste,
            Boolean comGarantia,
            @DecimalMin(value = "0.01", message = "Percentual inválido")
            @DecimalMax(value = "100", message = "Percentual inválido") BigDecimal garantiaPercentual,
            Long garantiaModalidadeId,
            LocalDate garantiaDataRecebimento,
            LocalDate garantiaDataValidade,
            Boolean garantiaComDevolucao,
            LocalDate garantiaDataDevolucao,
            @NotEmpty(message = "Informe ao menos um fornecedor") List<Long> fornecedorIds,
            List<Long> centroCustoIds,
            Boolean reforma) {

        DadosContrato dados() {
            return new DadosContrato(unidadeGestoraId, numero, ano, processoAdministrativo, situacao, objeto, justificativa, naturezaDespesaId, classificacaoId,
                    Boolean.TRUE.equals(rateioCentrosCusto), formaContratacao, modalidadeId, numeroLicitacao, fundamentacaoId,
                    dispositivoLegalId, valorOriginal, assinadoPor, dataAssinatura, dataPublicacao, dataInicioVigencia,
                    dataOrdemServico, prazoVigencia, unidadePrazo, Boolean.TRUE.equals(comReajuste), indiceReajusteId, mesReajuste,
                    dataReajuste, Boolean.TRUE.equals(comGarantia), garantiaPercentual, garantiaModalidadeId, garantiaDataRecebimento,
                    garantiaDataValidade, Boolean.TRUE.equals(garantiaComDevolucao), garantiaDataDevolucao, fornecedorIds, centroCustoIds, Boolean.TRUE.equals(reforma));
        }
    }

    @GetMapping("/contratos/{id}")
    @Transactional(readOnly = true)
    ContratoDto consultar(@PathVariable Long id) {
        return dto(servico.contrato(id));
    }

    @PostMapping("/contratos")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    ContratoDto incluir(@Valid @RequestBody ContratoRequest r) {
        return dto(servico.incluirContrato(r.dados()));
    }

    @PutMapping("/contratos/{id}")
    @Transactional
    ContratoDto alterar(@PathVariable Long id, @Valid @RequestBody ContratoRequest r) {
        return dto(servico.alterarContrato(id, r.dados()));
    }

    // ---------- Aditivos e reajustes ----------

    record AditivoDto(Long id, EspecieAditivo especie, String nome, Ref tipoAditivo, Ref indiceReajuste,
                      BigDecimal percentualIndice, BigDecimal valor, BigDecimal percentualSobreOriginal,
                      LocalDate dataAssinatura, LocalDate dataPublicacao, LocalDate dataInicioVigencia,
                      Integer prazoVigencia, UnidadePrazo unidadePrazo, LocalDate dataFinal, boolean comGarantia,
                      BigDecimal garantiaPercentual, BigDecimal garantiaValor, Ref garantiaModalidade,
                      LocalDate garantiaDataRecebimento, LocalDate garantiaDataValidade,
                      boolean garantiaComDevolucao, LocalDate garantiaDataDevolucao, String observacao,
                      Instant alteradoEm, String alteradoPor, Versao versao) {
    }

    private static BigDecimal percentual(BigDecimal valor, BigDecimal base) {
        return base == null || base.signum() == 0 ? null
                : valor.multiply(BigDecimal.valueOf(100)).divide(base, 2, RoundingMode.HALF_UP);
    }

    private static AditivoDto aditivoDto(Aditivo a) {
        return new AditivoDto(a.getId(), a.getEspecie(), a.getNome(), Ref.de(a.getTipoAditivo()),
                Ref.de(a.getIndiceReajuste()), a.getPercentualIndice(), a.getValor(),
                percentual(a.getValor(), a.getContrato().getValorOriginal()), a.getDataAssinatura(),
                a.getDataPublicacao(), a.getDataInicioVigencia(), a.getPrazoVigencia(), a.getUnidadePrazo(),
                a.getDataFinal(), a.isComGarantia(), a.getGarantiaPercentual(), a.getGarantiaValor(),
                Ref.de(a.getGarantiaModalidade()), a.getGarantiaDataRecebimento(), a.getGarantiaDataValidade(), a.isGarantiaComDevolucao(), a.getGarantiaDataDevolucao(),
                a.getObservacao(), a.getAlteradoEm() != null ? a.getAlteradoEm() : a.getCriadoEm(),
                a.getAlteradoPor() != null ? a.getAlteradoPor() : a.getCriadoPor(), Versao.de(a));
    }

    /**
     * Aditivos e reajustes do contrato com o resumo: acréscimos e supressões somados (em valor e % do valor
     * original) e aviso quando os acréscimos passam do limite do art. 125 (apenas aviso, não bloqueia).
     */
    record AditivosDto(BigDecimal valorOriginal, BigDecimal acrescimos, BigDecimal supressoes, BigDecimal reajustes,
                       BigDecimal valorAtual, BigDecimal percentualAcrescimos, BigDecimal percentualSupressoes,
                       BigDecimal limiteAcrescimo, boolean acimaDoLimite, LocalDate dataFinal, LocalDate dataFinalAtual,
                       List<AditivoDto> itens) {
    }

    @GetMapping("/contratos/{id}/aditivos")
    @Transactional(readOnly = true)
    AditivosDto aditivos(@PathVariable Long id) {
        Contrato c = servico.contrato(id);
        List<Aditivo> lista = servico.aditivos(id);
        BigDecimal acrescimos = BigDecimal.ZERO;
        BigDecimal supressoes = BigDecimal.ZERO;
        BigDecimal reajustes = BigDecimal.ZERO;
        for (Aditivo a : lista) {
            if (a.getEspecie() == EspecieAditivo.REAJUSTE) {
                reajustes = reajustes.add(a.getValor());
            } else if (a.getValor().signum() > 0) {
                acrescimos = acrescimos.add(a.getValor());
            } else {
                supressoes = supressoes.add(a.getValor().negate());
            }
        }
        BigDecimal limite = servico.limiteAcrescimo(c, lista);
        BigDecimal pctAcrescimos = percentual(acrescimos, c.getValorOriginal());
        return new AditivosDto(c.getValorOriginal(), acrescimos, supressoes, reajustes, c.getValorAtual(),
                pctAcrescimos, percentual(supressoes, c.getValorOriginal()),
                limite, pctAcrescimos != null && pctAcrescimos.compareTo(limite) > 0,
                c.getDataFinal(), c.getDataFinalAtual(), lista.stream().map(ContratoController::aditivoDto).toList());
    }

    record AditivoRequest(
            @NotNull(message = "Informe se é aditivo ou reajuste") EspecieAditivo especie,
            @NotBlank(message = "Informe o nome") @Size(max = 100, message = "No máximo 100 caracteres") String nome,
            Long tipoAditivoId,
            Long indiceReajusteId,
            @DecimalMin(value = "-100", message = "Percentual inválido")
            @DecimalMax(value = "1000", message = "Percentual inválido")
            @Digits(integer = 3, fraction = 4, message = "Percentual com no máximo 4 casas decimais") BigDecimal percentualIndice,
            @NotNull(message = "Informe o valor (0 se não altera o valor)")
            @Digits(integer = 13, fraction = 2, message = "Valor com no máximo 2 casas decimais") BigDecimal valor,
            LocalDate dataAssinatura,
            LocalDate dataPublicacao,
            LocalDate dataInicioVigencia,
            @Min(value = 1, message = "Prazo inválido") @Max(value = 36500, message = "Prazo inválido") Integer prazoVigencia,
            UnidadePrazo unidadePrazo,
            Boolean comGarantia,
            @DecimalMin(value = "0.01", message = "Percentual inválido")
            @DecimalMax(value = "100", message = "Percentual inválido") BigDecimal garantiaPercentual,
            @DecimalMin(value = "0.01", message = "Valor inválido")
            @Digits(integer = 13, fraction = 2, message = "Valor com no máximo 2 casas decimais") BigDecimal garantiaValor,
            Long garantiaModalidadeId,
            LocalDate garantiaDataRecebimento,
            LocalDate garantiaDataValidade,
            Boolean garantiaComDevolucao,
            LocalDate garantiaDataDevolucao,
            @Size(max = 2000, message = "No máximo 2000 caracteres") String observacao) {

        DadosAditivo dados() {
            return new DadosAditivo(nome, tipoAditivoId, indiceReajusteId, percentualIndice, valor, dataAssinatura,
                    dataPublicacao, dataInicioVigencia, prazoVigencia, unidadePrazo, Boolean.TRUE.equals(comGarantia),
                    garantiaPercentual, garantiaValor, garantiaModalidadeId, garantiaDataRecebimento,
                    garantiaDataValidade, Boolean.TRUE.equals(garantiaComDevolucao), garantiaDataDevolucao, observacao);
        }
    }

    @PostMapping("/contratos/{id}/aditivos")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    AditivoDto incluirAditivo(@PathVariable Long id, @Valid @RequestBody AditivoRequest r) {
        return aditivoDto(servico.incluirAditivo(id, r.especie(), r.dados()));
    }

    @PutMapping("/aditivos/{id}")
    @Transactional
    AditivoDto alterarAditivo(@PathVariable Long id, @Valid @RequestBody AditivoRequest r) {
        return aditivoDto(servico.alterarAditivo(id, r.dados()));
    }

    @DeleteMapping("/aditivos/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void excluirAditivo(@PathVariable Long id) {
        servico.excluirAditivo(id);
    }

    // ---------- Gestores e fiscais ----------

    record ResponsavelDto(Long id, PapelResponsavel papel, String descricaoPapel, boolean substituto, String nome,
                          String identificacao, Ref centroCusto, Long unidadeId, String unidade, String atoDesignacao, LocalDate dataInicio,
                          LocalDate dataPublicacao, LocalDate dataFim, boolean vigente, Instant alteradoEm,
                          String alteradoPor, Versao versao) {
        static ResponsavelDto de(Responsavel r, LocalDate hoje, Map<Long, String> unidades) {
            return new ResponsavelDto(r.getId(), r.getPapel(), r.descricaoPapel(), r.isSubstituto(), r.getNome(),
                    r.getIdentificacao(), Ref.de(r.getCentroCusto()), r.getUnidadeId(),
                    r.getUnidadeId() == null ? null : unidades.get(r.getUnidadeId()), r.getAtoDesignacao(), r.getDataInicio(),
                    r.getDataPublicacao(), r.getDataFim(), r.vigenteEm(hoje),
                    r.getAlteradoEm() != null ? r.getAlteradoEm() : r.getCriadoEm(),
                    r.getAlteradoPor() != null ? r.getAlteradoPor() : r.getCriadoPor(), Versao.de(r));
        }
    }

    record ResponsavelRequest(
            @NotNull(message = "Informe se é gestor ou fiscal") PapelResponsavel papel,
            Boolean substituto,
            @NotBlank(message = "Informe o nome") @Size(max = 200, message = "No máximo 200 caracteres") String nome,
            @Size(max = 50, message = "No máximo 50 caracteres") String identificacao,
            Long centroCustoId,
            Long unidadeId,
            @Size(max = 100, message = "No máximo 100 caracteres") String atoDesignacao,
            @NotNull(message = "Informe o início da designação") LocalDate dataInicio,
            LocalDate dataPublicacao,
            LocalDate dataFim) {

        DadosResponsavel dados() {
            return new DadosResponsavel(papel, Boolean.TRUE.equals(substituto), nome, identificacao, centroCustoId,
                    unidadeId, atoDesignacao, dataInicio, dataPublicacao, dataFim);
        }
    }

    @GetMapping("/contratos/{id}/responsaveis")
    @Transactional(readOnly = true)
    List<ResponsavelDto> responsaveis(@PathVariable Long id) {
        Map<Long, String> nomes = unidades.nomes();
        return servico.responsaveis(id).stream().map(r -> ResponsavelDto.de(r, servico.hoje(), nomes)).toList();
    }

    @PostMapping("/contratos/{id}/responsaveis")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    ResponsavelDto incluirResponsavel(@PathVariable Long id, @Valid @RequestBody ResponsavelRequest r) {
        return ResponsavelDto.de(servico.incluirResponsavel(id, r.dados()), servico.hoje(), unidades.nomes());
    }

    @PutMapping("/responsaveis/{id}")
    @Transactional
    ResponsavelDto alterarResponsavel(@PathVariable Long id, @Valid @RequestBody ResponsavelRequest r) {
        return ResponsavelDto.de(servico.alterarResponsavel(id, r.dados()), servico.hoje(), unidades.nomes());
    }

    @DeleteMapping("/responsaveis/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void excluirResponsavel(@PathVariable Long id) {
        servico.excluirResponsavel(id);
    }

    // ---------- Anexos ----------

    record AnexoDto(Long id, String titulo, Ref tipoAnexo, String nomeArquivo, String tipoConteudo, long tamanho,
                    boolean ativo, Instant criadoEm, String criadoPor, Instant desativadoEm, String desativadoPor, Versao versao) {
        static AnexoDto de(Anexo a) {
            return new AnexoDto(a.getId(), a.getTitulo(), Ref.de(a.getTipoAnexo()), a.getNomeArquivo(),
                    a.getTipoConteudo(), a.getTamanho(), a.isAtivo(), a.getCriadoEm(), a.getCriadoPor(),
                    a.getDesativadoEm(), a.getDesativadoPor(), Versao.de(a));
        }
    }

    @GetMapping("/contratos/{id}/anexos")
    @Transactional(readOnly = true)
    List<AnexoDto> anexos(@PathVariable Long id) {
        return servico.anexos(id).stream().map(AnexoDto::de).toList();
    }

    @PostMapping(path = "/contratos/{id}/anexos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    AnexoDto incluirAnexo(@PathVariable Long id, @RequestParam String titulo, @RequestParam Long tipoAnexoId,
                          @RequestPart("arquivo") MultipartFile arquivo) throws IOException {
        if (titulo.isBlank()) {
            throw new br.gov.sp.defensoria.grp.comum.RegraNegocioException("Informe o título do anexo.");
        }
        if (titulo.length() > 200) {
            throw new br.gov.sp.defensoria.grp.comum.RegraNegocioException("O título tem no máximo 200 caracteres.");
        }
        return AnexoDto.de(servico.incluirAnexo(id, titulo, tipoAnexoId, arquivo.getOriginalFilename(), arquivo.getBytes()));
    }

    @GetMapping("/anexos/{id}/arquivo")
    @Transactional(readOnly = true)
    ResponseEntity<byte[]> baixar(@PathVariable Long id) {
        Anexo a = servico.anexo(id);
        return ArquivoGuardado.baixar(a.getNomeArquivo(), a.getTipoConteudo(), a.getConteudo());
    }

    record TituloAnexoRequest(@NotBlank(message = "Informe o título do anexo")
                              @Size(max = 200, message = "No máximo 200 caracteres") String titulo) {
    }

    @PutMapping("/anexos/{id}")
    @Transactional
    AnexoDto alterarTitulo(@PathVariable Long id, @Valid @RequestBody TituloAnexoRequest req) {
        return AnexoDto.de(servico.alterarTituloAnexo(id, req.titulo()));
    }

    @PostMapping("/anexos/{id}/desativacao")
    @Transactional
    AnexoDto desativar(@PathVariable Long id) {
        return AnexoDto.de(servico.desativarAnexo(id));
    }
}
