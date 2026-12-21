package br.gov.sp.defensoria.grp.contratos.fiscalizacao;

import br.gov.sp.defensoria.grp.contratos.dominio.Contrato;
import br.gov.sp.defensoria.grp.contratos.dominio.Fornecedor;
import br.gov.sp.defensoria.grp.contratos.dominio.PapelResponsavel;
import br.gov.sp.defensoria.grp.contratos.dominio.Responsavel;
import br.gov.sp.defensoria.grp.contratos.dominio.TipoDocumentoPagamento;
import br.gov.sp.defensoria.grp.contratos.fiscalizacao.FiscalizacaoService.DadosAteste;
import br.gov.sp.defensoria.grp.contratos.fiscalizacao.FiscalizacaoService.DadosOcorrencia;
import br.gov.sp.defensoria.grp.contratos.fiscalizacao.FiscalizacaoService.DadosProcesso;
import br.gov.sp.defensoria.grp.contratos.fiscalizacao.FiscalizacaoService.ResultadoInformado;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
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

/** Fiscalização do contrato: ocorrências, IMR/ANS e glosas, ateste de faturas e processos sancionatórios. */
@RestController
@RequestMapping("/api/v1")
class FiscalizacaoController {

    private final FiscalizacaoService servico;

    FiscalizacaoController(FiscalizacaoService servico) {
        this.servico = servico;
    }

    record ResponsavelRef(Long id, PapelResponsavel papel, String descricaoPapel, String nome, String identificacao) {
        static ResponsavelRef de(Responsavel r) {
            return r == null ? null : new ResponsavelRef(r.getId(), r.getPapel(), r.descricaoPapel(), r.getNome(),
                    r.getIdentificacao());
        }
    }

    record FornecedorRef(Long id, String documento, String nome) {
        static FornecedorRef de(Fornecedor f) {
            return new FornecedorRef(f.getId(), f.getDocumento(), f.getNome());
        }
    }

    private static Instant alteradoEm(br.gov.sp.defensoria.grp.comum.EntidadeAuditavel e) {
        return e.getAlteradoEm() != null ? e.getAlteradoEm() : e.getCriadoEm();
    }

    private static String alteradoPor(br.gov.sp.defensoria.grp.comum.EntidadeAuditavel e) {
        return e.getAlteradoPor() != null ? e.getAlteradoPor() : e.getCriadoPor();
    }

    // ---------- Resumo da fiscalização ----------

    record ResumoDto(long ocorrenciasAbertas, long ocorrenciasComPrazoVencido, long processosEmAndamento,
                     long sancoesEmVigor, BigDecimal multasADescontar, long atestesEmRascunho,
                     boolean semGestorVigente, boolean semFiscalVigente) {
    }

    @GetMapping("/contratos/{id}/fiscalizacao")
    @Transactional(readOnly = true)
    ResumoDto resumo(@PathVariable Long id) {
        LocalDate hoje = servico.hoje();
        List<Ocorrencia> ocorrencias = servico.ocorrencias(id);
        List<ProcessoSancionatorio> processos = servico.processos(id);
        List<Responsavel> designados = servico.responsaveis(id).stream().filter(r -> r.vigenteEm(hoje)).toList();
        return new ResumoDto(
                ocorrencias.stream().filter(o -> o.getSituacao() == Ocorrencia.Situacao.ABERTA).count(),
                ocorrencias.stream().filter(o -> o.prazoVencido(hoje)).count(),
                processos.stream().filter(p -> emAndamento(p.fase(hoje))).count(),
                processos.stream().filter(p -> p.sancaoEmVigor() && emVigor(p, hoje)).count(),
                processos.stream().filter(ProcessoSancionatorio::multaADescontar).map(ProcessoSancionatorio::getValorMulta)
                        .reduce(BigDecimal.ZERO, BigDecimal::add),
                servico.atestes(id).stream().filter(a -> a.getSituacao() == Ateste.Situacao.RASCUNHO).count(),
                designados.stream().noneMatch(r -> r.getPapel() == PapelResponsavel.GESTOR),
                designados.stream().noneMatch(r -> r.getPapel() != PapelResponsavel.GESTOR));
    }

    private static boolean emAndamento(ProcessoSancionatorio.Fase f) {
        return f != ProcessoSancionatorio.Fase.CONCLUIDO && f != ProcessoSancionatorio.Fase.ARQUIVADO;
    }

    /** Sanção com efeito hoje: advertência e multa valem desde a decisão; impedimento/inidoneidade no período. */
    private static boolean emVigor(ProcessoSancionatorio p, LocalDate hoje) {
        if (p.getDataFimEfeitos() != null) {
            return !p.getDataInicioEfeitos().isAfter(hoje) && !p.getDataFimEfeitos().isBefore(hoje);
        }
        return true;
    }

    // ---------- Ocorrências ----------

    record OcorrenciaDto(Long id, int numero, String numeroFormatado, Ocorrencia.Tipo tipo,
                         Ocorrencia.Gravidade gravidade, LocalDate dataOcorrencia, String assunto, String descricao,
                         ResponsavelRef responsavel, LocalDate prazoRegularizacao, boolean prazoVencido,
                         LocalDate dataCiencia, String resposta, LocalDate dataResposta, Ocorrencia.Situacao situacao,
                         LocalDate dataEncerramento, Long processoSancionatorioId, Instant alteradoEm,
                         String alteradoPor) {
        static OcorrenciaDto de(Ocorrencia o, LocalDate hoje) {
            return new OcorrenciaDto(o.getId(), o.getNumero(), o.numeroFormatado(), o.getTipo(), o.getGravidade(),
                    o.getDataOcorrencia(), o.getAssunto(), o.getDescricao(), ResponsavelRef.de(o.getResponsavel()),
                    o.getPrazoRegularizacao(), o.prazoVencido(hoje), o.getDataCiencia(), o.getResposta(),
                    o.getDataResposta(), o.getSituacao(), o.getDataEncerramento(),
                    o.getProcessoSancionatorio() == null ? null : o.getProcessoSancionatorio().getId(),
                    FiscalizacaoController.alteradoEm(o), FiscalizacaoController.alteradoPor(o));
        }
    }

    record OcorrenciaRequest(
            @NotNull(message = "Informe se é ocorrência ou notificação") Ocorrencia.Tipo tipo,
            @NotNull(message = "Informe a gravidade") Ocorrencia.Gravidade gravidade,
            @NotNull(message = "Informe a data") LocalDate dataOcorrencia,
            @NotBlank(message = "Informe o assunto") @Size(max = 200, message = "No máximo 200 caracteres") String assunto,
            @NotBlank(message = "Descreva a ocorrência") @Size(max = 4000, message = "No máximo 4000 caracteres") String descricao,
            @NotNull(message = "Informe quem registra") Long responsavelId,
            LocalDate prazoRegularizacao,
            LocalDate dataCiencia,
            @Size(max = 4000, message = "No máximo 4000 caracteres") String resposta,
            LocalDate dataResposta,
            Ocorrencia.Situacao situacao,
            LocalDate dataEncerramento) {

        DadosOcorrencia dados() {
            return new DadosOcorrencia(tipo, gravidade, dataOcorrencia, assunto, descricao, responsavelId,
                    prazoRegularizacao, dataCiencia, resposta, dataResposta, situacao, dataEncerramento);
        }
    }

    @GetMapping("/contratos/{id}/ocorrencias")
    @Transactional(readOnly = true)
    List<OcorrenciaDto> ocorrencias(@PathVariable Long id) {
        LocalDate hoje = servico.hoje();
        return servico.ocorrencias(id).stream().map(o -> OcorrenciaDto.de(o, hoje)).toList();
    }

    @PostMapping("/contratos/{id}/ocorrencias")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    OcorrenciaDto incluirOcorrencia(@PathVariable Long id, @Valid @RequestBody OcorrenciaRequest r) {
        return OcorrenciaDto.de(servico.incluirOcorrencia(id, r.dados()), servico.hoje());
    }

    @PutMapping("/ocorrencias/{id}")
    @Transactional
    OcorrenciaDto alterarOcorrencia(@PathVariable Long id, @Valid @RequestBody OcorrenciaRequest r) {
        return OcorrenciaDto.de(servico.alterarOcorrencia(id, r.dados()), servico.hoje());
    }

    @DeleteMapping("/ocorrencias/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void excluirOcorrencia(@PathVariable Long id) {
        servico.excluirOcorrencia(id);
    }

    // ---------- IMR / ANS ----------

    record FaixaDto(BigDecimal de, BigDecimal ate,
                    @NotNull(message = "Informe o percentual de glosa da faixa")
                    @DecimalMin(value = "0", message = "Percentual inválido")
                    @DecimalMax(value = "100", message = "Percentual inválido")
                    @Digits(integer = 3, fraction = 4, message = "Percentual com no máximo 4 casas decimais")
                    BigDecimal percentualGlosa) {
    }

    record IndicadorDto(Long id, String nome, String finalidade, String meta, String formaAfericao,
                        String unidadeMedida, boolean ativo, List<FaixaDto> faixas, Instant alteradoEm,
                        String alteradoPor) {
        static IndicadorDto de(IndicadorImr i) {
            return new IndicadorDto(i.getId(), i.getNome(), i.getFinalidade(), i.getMeta(), i.getFormaAfericao(),
                    i.getUnidadeMedida(), i.isAtivo(),
                    i.getFaixas().stream().map(f -> new FaixaDto(f.de(), f.ate(), f.percentualGlosa())).toList(),
                    FiscalizacaoController.alteradoEm(i), FiscalizacaoController.alteradoPor(i));
        }
    }

    record ImrDto(BigDecimal glosaMaximaPercentual, List<IndicadorDto> indicadores) {
    }

    record IndicadorRequest(
            @NotBlank(message = "Informe o nome do indicador") @Size(max = 200, message = "No máximo 200 caracteres") String nome,
            @Size(max = 1000, message = "No máximo 1000 caracteres") String finalidade,
            @NotBlank(message = "Informe a meta") @Size(max = 500, message = "No máximo 500 caracteres") String meta,
            @Size(max = 1000, message = "No máximo 1000 caracteres") String formaAfericao,
            @Size(max = 30, message = "No máximo 30 caracteres") String unidadeMedida,
            Boolean ativo,
            @NotEmpty(message = "Informe ao menos uma faixa") List<@Valid FaixaDto> faixas) {

        IndicadorImr.Dados dados() {
            return new IndicadorImr.Dados(nome, finalidade, meta, formaAfericao, unidadeMedida, !Boolean.FALSE.equals(ativo),
                    faixas.stream().map(f -> new IndicadorImr.Faixa(f.de(), f.ate(), f.percentualGlosa())).toList());
        }
    }

    @GetMapping("/contratos/{id}/imr")
    @Transactional(readOnly = true)
    ImrDto imr(@PathVariable Long id) {
        Contrato c = servico.contrato(id);
        return new ImrDto(c.getGlosaMaximaPercentual(), servico.indicadores(id).stream().map(IndicadorDto::de).toList());
    }

    record GlosaMaximaRequest(@DecimalMin(value = "0.0001", message = "Percentual inválido")
                              @DecimalMax(value = "100", message = "Percentual inválido")
                              @Digits(integer = 3, fraction = 4, message = "Percentual com no máximo 4 casas decimais")
                              BigDecimal glosaMaximaPercentual) {
    }

    @PutMapping("/contratos/{id}/imr")
    @Transactional
    ImrDto definirGlosaMaxima(@PathVariable Long id, @Valid @RequestBody GlosaMaximaRequest r) {
        servico.definirGlosaMaxima(id, r.glosaMaximaPercentual());
        return imr(id);
    }

    @PostMapping("/contratos/{id}/indicadores-imr")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    IndicadorDto incluirIndicador(@PathVariable Long id, @Valid @RequestBody IndicadorRequest r) {
        return IndicadorDto.de(servico.incluirIndicador(id, r.dados()));
    }

    @PutMapping("/indicadores-imr/{id}")
    @Transactional
    IndicadorDto alterarIndicador(@PathVariable Long id, @Valid @RequestBody IndicadorRequest r) {
        return IndicadorDto.de(servico.alterarIndicador(id, r.dados()));
    }

    @DeleteMapping("/indicadores-imr/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void excluirIndicador(@PathVariable Long id) {
        servico.excluirIndicador(id);
    }

    // ---------- Atestes ----------

    record ResultadoDto(Long indicadorId, String indicador, String meta, String unidadeMedida, BigDecimal resultado,
                        BigDecimal percentualGlosa, String justificativa) {
    }

    record AtesteDto(Long id, LocalDate competencia, TipoDocumentoPagamento tipoDocumento, String numeroDocumento,
                     LocalDate dataEmissao, BigDecimal valorDocumento, BigDecimal percentualGlosaImr,
                     BigDecimal valorGlosaImr, BigDecimal glosaAdicional, String motivoGlosaAdicional,
                     BigDecimal glosaTotal, BigDecimal valorAtestado, ResponsavelRef responsavel, LocalDate dataAteste,
                     Ateste.Situacao situacao, String observacao, List<ResultadoDto> resultados, Instant alteradoEm,
                     String alteradoPor) {
        static AtesteDto de(Ateste a) {
            return new AtesteDto(a.getId(), a.getCompetencia(), a.getTipoDocumento(), a.getNumeroDocumento(),
                    a.getDataEmissao(), a.getValorDocumento(), a.getPercentualGlosaImr(), a.getValorGlosaImr(),
                    a.getGlosaAdicional(), a.getMotivoGlosaAdicional(), a.glosaTotal(), a.getValorAtestado(),
                    ResponsavelRef.de(a.getResponsavel()), a.getDataAteste(), a.getSituacao(), a.getObservacao(),
                    a.getResultados().stream()
                            .map(r -> new ResultadoDto(r.getIndicador().getId(), r.getIndicador().getNome(),
                                    r.getIndicador().getMeta(), r.getIndicador().getUnidadeMedida(), r.getResultado(),
                                    r.getPercentualGlosa(), r.getJustificativa()))
                            .sorted(Comparator.comparing(ResultadoDto::indicadorId)).toList(),
                    FiscalizacaoController.alteradoEm(a), FiscalizacaoController.alteradoPor(a));
        }
    }

    record ResultadoRequest(@NotNull(message = "Informe o indicador") Long indicadorId,
                            @Digits(integer = 11, fraction = 4, message = "Resultado com no máximo 4 casas decimais")
                            BigDecimal resultado,
                            @Size(max = 1000, message = "No máximo 1000 caracteres") String justificativa) {
    }

    record AtesteRequest(
            @NotNull(message = "Informe o mês de referência") LocalDate competencia,
            @NotNull(message = "Informe o tipo de documento") TipoDocumentoPagamento tipoDocumento,
            @NotBlank(message = "Informe o número do documento") @Size(max = 30, message = "No máximo 30 caracteres") String numeroDocumento,
            LocalDate dataEmissao,
            @NotNull(message = "Informe o valor do documento") @DecimalMin(value = "0.01", message = "Valor inválido")
            @Digits(integer = 13, fraction = 2, message = "Valor com no máximo 2 casas decimais") BigDecimal valorDocumento,
            @DecimalMin(value = "0", message = "A glosa não pode ser negativa")
            @Digits(integer = 13, fraction = 2, message = "Valor com no máximo 2 casas decimais") BigDecimal glosaAdicional,
            @Size(max = 1000, message = "No máximo 1000 caracteres") String motivoGlosaAdicional,
            Long responsavelId,
            LocalDate dataAteste,
            @Size(max = 2000, message = "No máximo 2000 caracteres") String observacao,
            List<@Valid ResultadoRequest> resultados) {

        DadosAteste dados() {
            return new DadosAteste(competencia, tipoDocumento, numeroDocumento, dataEmissao, valorDocumento,
                    glosaAdicional, motivoGlosaAdicional, responsavelId, dataAteste, observacao,
                    resultados == null ? List.of() : resultados.stream()
                            .map(r -> new ResultadoInformado(r.indicadorId(), r.resultado(), r.justificativa())).toList());
        }
    }

    @GetMapping("/contratos/{id}/atestes")
    @Transactional(readOnly = true)
    List<AtesteDto> atestes(@PathVariable Long id) {
        return servico.atestes(id).stream().map(AtesteDto::de).toList();
    }

    @GetMapping("/atestes/{id}")
    @Transactional(readOnly = true)
    AtesteDto ateste(@PathVariable Long id) {
        return AtesteDto.de(servico.ateste(id));
    }

    @PostMapping("/contratos/{id}/atestes")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    AtesteDto incluirAteste(@PathVariable Long id, @Valid @RequestBody AtesteRequest r) {
        return AtesteDto.de(servico.incluirAteste(id, r.dados()));
    }

    @PutMapping("/atestes/{id}")
    @Transactional
    AtesteDto alterarAteste(@PathVariable Long id, @Valid @RequestBody AtesteRequest r) {
        return AtesteDto.de(servico.alterarAteste(id, r.dados()));
    }

    @PostMapping("/atestes/{id}/atestado")
    @Transactional
    AtesteDto atestar(@PathVariable Long id) {
        return AtesteDto.de(servico.atestar(id));
    }

    @PostMapping("/atestes/{id}/reabertura")
    @Transactional
    AtesteDto reabrir(@PathVariable Long id) {
        return AtesteDto.de(servico.reabrirAteste(id));
    }

    @DeleteMapping("/atestes/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void excluirAteste(@PathVariable Long id) {
        servico.excluirAteste(id);
    }

    // ---------- Processos sancionatórios ----------

    record ProcessoDto(Long id, FornecedorRef fornecedor, String processoAdministrativo, LocalDate dataAbertura,
                       ProcessoSancionatorio.Infracao infracao, String descricaoInfracao,
                       ProcessoSancionatorio.Sancao sancaoProposta, String descricaoFatos, LocalDate dataNotificacao,
                       LocalDate prazoDefesa, LocalDate dataDefesa, ProcessoSancionatorio.Decisao decisao,
                       LocalDate dataDecisao, String fundamentoDecisao, ProcessoSancionatorio.Sancao sancaoAplicada,
                       BigDecimal valorMulta, BigDecimal percentualMulta, Short prazoMeses,
                       LocalDate dataInicioEfeitos, LocalDate dataFimEfeitos, LocalDate dataPublicacao,
                       LocalDate dataIntimacaoDecisao, LocalDate prazoRecurso, LocalDate dataRecurso,
                       ProcessoSancionatorio.ResultadoRecurso resultadoRecurso, LocalDate dataJulgamentoRecurso,
                       ProcessoSancionatorio.FormaCobranca formaCobrancaMulta,
                       ProcessoSancionatorio.SituacaoMulta situacaoMulta, LocalDate dataRegistroCadastro,
                       LocalDate prazoRegistroCadastro, String observacao, ProcessoSancionatorio.Fase fase,
                       String descricaoFase, List<String> pendencias, List<OcorrenciaDto> ocorrencias,
                       Instant alteradoEm, String alteradoPor) {
    }

    private ProcessoDto dto(ProcessoSancionatorio p, LocalDate hoje) {
        BigDecimal pct = p.getValorMulta() == null || p.getContrato().getValorOriginal().signum() == 0 ? null
                : p.getValorMulta().multiply(BigDecimal.valueOf(100))
                        .divide(p.getContrato().getValorOriginal(), 2, java.math.RoundingMode.HALF_UP);
        ProcessoSancionatorio.Fase fase = p.fase(hoje);
        return new ProcessoDto(p.getId(), FornecedorRef.de(p.getFornecedor()), p.getProcessoAdministrativo(),
                p.getDataAbertura(), p.getInfracao(), p.getInfracao().descricao(), p.getSancaoProposta(),
                p.getDescricaoFatos(), p.getDataNotificacao(), p.prazoDefesa(), p.getDataDefesa(), p.getDecisao(),
                p.getDataDecisao(), p.getFundamentoDecisao(), p.getSancaoAplicada(), p.getValorMulta(), pct,
                p.getPrazoMeses(), p.getDataInicioEfeitos(), p.getDataFimEfeitos(), p.getDataPublicacao(),
                p.getDataIntimacaoDecisao(), p.prazoRecurso(), p.getDataRecurso(), p.getResultadoRecurso(),
                p.getDataJulgamentoRecurso(), p.getFormaCobrancaMulta(), p.getSituacaoMulta(),
                p.getDataRegistroCadastro(), p.prazoRegistroCadastro(), p.getObservacao(), fase, fase.nome(),
                p.pendencias(hoje),
                servico.ocorrenciasDoProcesso(p.getId()).stream().map(o -> OcorrenciaDto.de(o, hoje)).toList(),
                FiscalizacaoController.alteradoEm(p), FiscalizacaoController.alteradoPor(p));
    }

    record ProcessoRequest(
            @NotNull(message = "Informe o fornecedor") Long fornecedorId,
            @Size(max = 30, message = "No máximo 30 caracteres") String processoAdministrativo,
            @NotNull(message = "Informe a data de abertura") LocalDate dataAbertura,
            @NotNull(message = "Informe a infração (art. 155)") ProcessoSancionatorio.Infracao infracao,
            @NotNull(message = "Informe a sanção proposta") ProcessoSancionatorio.Sancao sancaoProposta,
            @NotBlank(message = "Descreva os fatos") @Size(max = 4000, message = "No máximo 4000 caracteres") String descricaoFatos,
            LocalDate dataNotificacao,
            LocalDate dataDefesa,
            ProcessoSancionatorio.Decisao decisao,
            LocalDate dataDecisao,
            @Size(max = 4000, message = "No máximo 4000 caracteres") String fundamentoDecisao,
            ProcessoSancionatorio.Sancao sancaoAplicada,
            @DecimalMin(value = "0.01", message = "Valor inválido")
            @Digits(integer = 13, fraction = 2, message = "Valor com no máximo 2 casas decimais") BigDecimal valorMulta,
            Integer prazoMeses,
            LocalDate dataInicioEfeitos,
            LocalDate dataPublicacao,
            LocalDate dataIntimacaoDecisao,
            LocalDate dataRecurso,
            ProcessoSancionatorio.ResultadoRecurso resultadoRecurso,
            LocalDate dataJulgamentoRecurso,
            ProcessoSancionatorio.FormaCobranca formaCobrancaMulta,
            ProcessoSancionatorio.SituacaoMulta situacaoMulta,
            LocalDate dataRegistroCadastro,
            @Size(max = 2000, message = "No máximo 2000 caracteres") String observacao,
            List<Long> ocorrenciaIds) {

        DadosProcesso dados() {
            return new DadosProcesso(fornecedorId, processoAdministrativo, dataAbertura, infracao, sancaoProposta,
                    descricaoFatos, dataNotificacao, dataDefesa, decisao, dataDecisao, fundamentoDecisao, sancaoAplicada,
                    valorMulta, prazoMeses, dataInicioEfeitos, dataPublicacao, dataIntimacaoDecisao, dataRecurso,
                    resultadoRecurso, dataJulgamentoRecurso, formaCobrancaMulta, situacaoMulta, dataRegistroCadastro,
                    observacao, ocorrenciaIds);
        }
    }

    @GetMapping("/contratos/{id}/processos-sancionatorios")
    @Transactional(readOnly = true)
    List<ProcessoDto> processos(@PathVariable Long id) {
        LocalDate hoje = servico.hoje();
        return servico.processos(id).stream().map(p -> dto(p, hoje)).toList();
    }

    @PostMapping("/contratos/{id}/processos-sancionatorios")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    ProcessoDto incluirProcesso(@PathVariable Long id, @Valid @RequestBody ProcessoRequest r) {
        return dto(servico.incluirProcesso(id, r.dados()), servico.hoje());
    }

    @PutMapping("/processos-sancionatorios/{id}")
    @Transactional
    ProcessoDto alterarProcesso(@PathVariable Long id, @Valid @RequestBody ProcessoRequest r) {
        return dto(servico.alterarProcesso(id, r.dados()), servico.hoje());
    }

    @DeleteMapping("/processos-sancionatorios/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void excluirProcesso(@PathVariable Long id) {
        servico.excluirProcesso(id);
    }

    // ---------- Histórico para o ateste ----------

    record ContratoResumo(Long id, String numeroFormatado, String unidadeGestora, String processoAdministrativo,
                          String objeto, List<FornecedorRef> fornecedores, LocalDate dataInicioVigencia,
                          LocalDate dataFinalAtual, BigDecimal valorAtual, BigDecimal glosaMaximaPercentual) {
    }

    record DesignadoDto(Long id, String descricaoPapel, String nome, String identificacao, String atoDesignacao,
                        LocalDate dataInicio, LocalDate dataFim) {
    }

    record AtesteAnteriorDto(Long id, LocalDate competencia, String documento, BigDecimal valorDocumento,
                             BigDecimal glosaTotal, BigDecimal valorAtestado, Ateste.Situacao situacao) {
    }

    record HistoricoDto(ContratoResumo contrato, AtesteDto ateste, LocalDate inicioCompetencia,
                        LocalDate fimCompetencia, List<DesignadoDto> designados, List<OcorrenciaDto> ocorrencias,
                        List<ProcessoDto> processos, BigDecimal multasADescontar,
                        List<AtesteAnteriorDto> atestesAnteriores, Instant geradoEm) {
    }

    /**
     * Histórico do contrato no mês da fatura, para instruir o ateste: quem estava designado, ocorrências do mês e
     * as que seguem abertas, avaliação do IMR com as glosas, processos sancionatórios em andamento ou decididos no mês,
     * multas a descontar e os atestes anteriores.
     */
    @GetMapping("/atestes/{id}/historico")
    @Transactional(readOnly = true)
    HistoricoDto historico(@PathVariable Long id) {
        LocalDate hoje = servico.hoje();
        Ateste a = servico.ateste(id);
        Contrato c = a.getContrato();
        LocalDate inicio = a.getCompetencia();
        LocalDate fim = inicio.plusMonths(1).minusDays(1);
        var ug = c.getUnidadeGestora();
        ContratoResumo contrato = new ContratoResumo(c.getId(), c.numeroFormatado(), ug.getCodigo() + " - " + ug.getNome(),
                c.getProcessoAdministrativo(), c.getObjeto(),
                c.getFornecedores().stream().map(FornecedorRef::de).sorted(Comparator.comparing(FornecedorRef::nome)).toList(),
                c.getDataInicioVigencia(), c.getDataFinalAtual(), c.getValorAtual(), c.getGlosaMaximaPercentual());
        List<DesignadoDto> designados = servico.responsaveis(c.getId()).stream()
                .filter(r -> r.vigenteEntre(inicio, fim))
                .sorted(Comparator.comparing((Responsavel r) -> r.getPapel().ordinal()).thenComparing(Responsavel::isSubstituto)
                        .thenComparing(Responsavel::getNome))
                .map(r -> new DesignadoDto(r.getId(), r.descricaoPapel(), r.getNome(), r.getIdentificacao(),
                        r.getAtoDesignacao(), r.getDataInicio(), r.getDataFim()))
                .toList();
        List<OcorrenciaDto> ocorrencias = servico.ocorrencias(c.getId()).stream()
                .filter(o -> !o.getDataOcorrencia().isAfter(fim) && (!o.getDataOcorrencia().isBefore(inicio)
                        || o.getSituacao() == Ocorrencia.Situacao.ABERTA
                        || o.getDataEncerramento() != null && !o.getDataEncerramento().isBefore(inicio)))
                .sorted(Comparator.comparing(Ocorrencia::getNumero))
                .map(o -> OcorrenciaDto.de(o, hoje)).toList();
        List<ProcessoSancionatorio> processos = servico.processos(c.getId()).stream()
                .filter(p -> !p.getDataAbertura().isAfter(fim) && (emAndamento(p.fase(hoje)) || p.multaADescontar()
                        || p.getDataDecisao() != null && !p.getDataDecisao().isBefore(inicio)))
                .toList();
        BigDecimal multas = processos.stream().filter(ProcessoSancionatorio::multaADescontar)
                .map(ProcessoSancionatorio::getValorMulta).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<AtesteAnteriorDto> anteriores = servico.atestes(c.getId()).stream()
                .filter(x -> !x.getId().equals(a.getId()) && x.getCompetencia().isBefore(inicio))
                .limit(6)
                .map(x -> new AtesteAnteriorDto(x.getId(), x.getCompetencia(), x.getNumeroDocumento(), x.getValorDocumento(),
                        x.glosaTotal(), x.getValorAtestado(), x.getSituacao()))
                .toList();
        return new HistoricoDto(contrato, AtesteDto.de(a), inicio, fim, designados, ocorrencias,
                processos.stream().map(p -> dto(p, hoje)).toList(), multas, anteriores, Instant.now());
    }
}
