package br.gov.sp.defensoria.grp.contratos.fiscalizacao;

import br.gov.sp.defensoria.grp.comum.Liberacao;
import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.Trava;
import br.gov.sp.defensoria.grp.comum.acesso.Area;
import br.gov.sp.defensoria.grp.comum.regras.ListaSistema;
import br.gov.sp.defensoria.grp.comum.regras.ListasDoSistema;
import br.gov.sp.defensoria.grp.contratos.dominio.Contrato;
import br.gov.sp.defensoria.grp.contratos.dominio.DespesaSemContrato;
import br.gov.sp.defensoria.grp.contratos.dominio.Fornecedor;
import br.gov.sp.defensoria.grp.contratos.dominio.NotaLancamento;
import br.gov.sp.defensoria.grp.contratos.dominio.Pagamento;
import br.gov.sp.defensoria.grp.contratos.dominio.Responsavel;
import br.gov.sp.defensoria.grp.contratos.infra.ContratoRepository;
import br.gov.sp.defensoria.grp.contratos.infra.DespesaSemContratoRepository;
import br.gov.sp.defensoria.grp.contratos.infra.FornecedorRepository;
import br.gov.sp.defensoria.grp.contratos.infra.NotaLancamentoRepository;
import br.gov.sp.defensoria.grp.contratos.infra.PagamentoRepository;
import br.gov.sp.defensoria.grp.contratos.infra.ResponsavelRepository;
import br.gov.sp.defensoria.grp.contratos.infra.TravaExecucao;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Fiscalização do contrato (Lei 14.133/2021): ocorrências e notificações, IMR/ANS com glosas, ateste de faturas e
 * processos sancionatórios. Gestores e fiscais por vigência ficam no cadastro do contrato (ContratosService).
 */
@Service
@Transactional
class FiscalizacaoService {

    private final ContratoRepository contratos;
    private final ResponsavelRepository responsaveis;
    private final FornecedorRepository fornecedores;
    private final OcorrenciaRepository ocorrencias;
    private final IndicadorImrRepository indicadores;
    private final AtesteRepository atestes;
    private final ProcessoSancionatorioRepository processos;
    private final PagamentoRepository pagamentos;
    private final DespesaSemContratoRepository despesas;
    private final NotaLancamentoRepository notas;
    private final ListasDoSistema listas;
    private final TravaExecucao trava;
    private final RegrasSancao regrasSancao;
    private final Clock relogio;

    FiscalizacaoService(ContratoRepository contratos, ResponsavelRepository responsaveis,
                        FornecedorRepository fornecedores, OcorrenciaRepository ocorrencias,
                        IndicadorImrRepository indicadores, AtesteRepository atestes,
                        ProcessoSancionatorioRepository processos, PagamentoRepository pagamentos,
                        DespesaSemContratoRepository despesas, TravaExecucao trava, RegrasSancao regrasSancao,
                        NotaLancamentoRepository notas, ListasDoSistema listas,
                        Optional<Clock> relogio) {
        this.regrasSancao = regrasSancao;
        this.notas = notas;
        this.listas = listas;
        this.contratos = contratos;
        this.responsaveis = responsaveis;
        this.fornecedores = fornecedores;
        this.ocorrencias = ocorrencias;
        this.indicadores = indicadores;
        this.atestes = atestes;
        this.processos = processos;
        this.pagamentos = pagamentos;
        this.despesas = despesas;
        this.trava = trava;
        this.relogio = relogio.orElse(Clock.systemDefaultZone());
    }

    LocalDate hoje() {
        return LocalDate.now(relogio);
    }

    @Transactional(readOnly = true)
    Contrato contrato(Long id) {
        return contratos.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Contrato não encontrado."));
    }

    private Responsavel responsavel(Long id) {
        return responsaveis.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Gestor/fiscal não encontrado."));
    }

    @Transactional(readOnly = true)
    List<Responsavel> responsaveis(Long contratoId) {
        return responsaveis.findAllByContratoIdOrderByPapelAscNomeAsc(contratoId);
    }

    /**
     * Pedido de registrar ou atestar sem estar designado: só o Administrador e a Direção do Departamento de Contratos
     * (tarefa "Registrar ocorrências e atestar sem designação").
     */
    record Direcao(String login, boolean autorizado) {
    }

    /** Login gravado como autor "pela direção": mantém o anterior; um novo pedido exige a permissão. */
    private static String autorDirecao(Direcao d, Long responsavelId, String anterior) {
        if (responsavelId != null || d == null) {
            return null;
        }
        if (anterior != null) {
            return anterior;
        }
        if (!d.autorizado()) {
            throw new RegraNegocioException("Só o gestor ou fiscal designado, o Administrador ou a Direção do "
                    + "Departamento de Contratos podem fazer este registro. Escolha o designado.");
        }
        return d.login() == null || d.login().isBlank() ? "sem login" : d.login();
    }

    // ---------- Ocorrências ----------

    record DadosOcorrencia(Ocorrencia.Tipo tipo, Ocorrencia.Gravidade gravidade, LocalDate dataOcorrencia,
                           String assunto, String descricao, Long responsavelId, Direcao direcao,
                           LocalDate prazoRegularizacao,
                           LocalDate dataCiencia, String resposta, LocalDate dataResposta,
                           Ocorrencia.Situacao situacao, LocalDate dataEncerramento) {
    }

    @Transactional(readOnly = true)
    List<Ocorrencia> ocorrencias(Long contratoId) {
        contrato(contratoId);
        return ocorrencias.findAllByContratoIdOrderByNumeroDesc(contratoId);
    }

    Ocorrencia incluirOcorrencia(Long contratoId, DadosOcorrencia d) {
        Contrato c = contrato(contratoId);
        return ocorrencias.save(new Ocorrencia(c, ocorrencias.ultimoNumero(contratoId) + 1, dados(d, null), hoje()));
    }

    Ocorrencia alterarOcorrencia(Long id, DadosOcorrencia d) {
        Ocorrencia o = ocorrencia(id);
        o.alterar(dados(d, o.getRegistradoPorDirecao()), hoje());
        return o;
    }

    void excluirOcorrencia(Long id) {
        Ocorrencia o = ocorrencia(id);
        if (o.getProcessoSancionatorio() != null) {
            throw new RegraNegocioException("Esta ocorrência está no processo sancionatório e não pode ser excluída. "
                    + "Retire-a do processo antes.");
        }
        ocorrencias.delete(o);
    }

    private Ocorrencia ocorrencia(Long id) {
        return ocorrencias.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Ocorrência não encontrada."));
    }

    private Ocorrencia.Dados dados(DadosOcorrencia d, String direcaoAnterior) {
        return new Ocorrencia.Dados(d.tipo(), d.gravidade(), d.dataOcorrencia(), d.assunto(), d.descricao(),
                d.responsavelId() == null ? null : responsavel(d.responsavelId()),
                autorDirecao(d.direcao(), d.responsavelId(), direcaoAnterior), d.prazoRegularizacao(), d.dataCiencia(), d.resposta(), d.dataResposta(),
                d.situacao(), d.dataEncerramento());
    }

    // ---------- IMR / ANS ----------

    @Transactional(readOnly = true)
    List<IndicadorImr> indicadores(Long contratoId) {
        contrato(contratoId);
        return indicadores.findAllByContratoIdOrderByIdAsc(contratoId);
    }

    IndicadorImr incluirIndicador(Long contratoId, IndicadorImr.Dados d) {
        return indicadores.save(new IndicadorImr(contrato(contratoId), d));
    }

    IndicadorImr alterarIndicador(Long id, IndicadorImr.Dados d) {
        IndicadorImr i = indicador(id);
        if (atestes.existsResultadoDoIndicador(id) && !mesmasFaixas(i.getFaixas(), d.faixas())) {
            throw new RegraNegocioException("Este indicador já foi usado em atestes: as faixas não podem mudar, para não "
                    + "alterar glosas já calculadas. Desative-o e inclua um novo indicador.");
        }
        i.alterar(d);
        return i;
    }

    private static boolean mesmasFaixas(List<IndicadorImr.Faixa> a, List<IndicadorImr.Faixa> b) {
        if (a.size() != b.size()) {
            return false;
        }
        for (int k = 0; k < a.size(); k++) {
            if (!igual(a.get(k).de(), b.get(k).de()) || !igual(a.get(k).ate(), b.get(k).ate())
                    || !igual(a.get(k).percentualGlosa(), b.get(k).percentualGlosa())) {
                return false;
            }
        }
        return true;
    }

    private static boolean igual(BigDecimal x, BigDecimal y) {
        return x == null ? y == null : y != null && x.compareTo(y) == 0;
    }

    void excluirIndicador(Long id) {
        IndicadorImr i = indicador(id);
        if (atestes.existsResultadoDoIndicador(id)) {
            throw new RegraNegocioException("Este indicador já foi usado em atestes e não pode ser excluído. "
                    + "Desmarque \"Ativo\" para que ele não seja mais pedido.");
        }
        indicadores.delete(i);
    }

    private IndicadorImr indicador(Long id) {
        return indicadores.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Indicador não encontrado."));
    }

    Contrato definirGlosaMaxima(Long contratoId, BigDecimal percentual) {
        Contrato c = contrato(contratoId);
        c.definirGlosaMaxima(percentual);
        return c;
    }

    /** Previsão contratual de desconto da multa no faturamento. */
    Contrato definirDescontoMultaFaturamento(Long contratoId, boolean previsto) {
        Contrato c = contrato(contratoId);
        if (!previsto && processos.findAllByContratoIdOrderByDataAberturaDescIdDesc(contratoId).stream()
                .anyMatch(p -> p.getFormaCobrancaMulta() == ProcessoSancionatorio.FormaCobranca.DESCONTO_PAGAMENTO)) {
            throw new RegraNegocioException("Há multa deste contrato cobrada por desconto no pagamento. Altere a forma "
                    + "de cobrança no processo sancionatório antes de retirar a previsão.");
        }
        c.definirDescontoMultaFaturamento(previsto);
        return c;
    }

    // ---------- Atestes ----------

    record ResultadoInformado(Long indicadorId, BigDecimal resultado, String justificativa) {
    }

    record DadosAteste(LocalDate competencia, String tipoDocumento, String numeroDocumento,
                       LocalDate dataEmissao, BigDecimal valorDocumento, BigDecimal glosaAdicional,
                       String motivoGlosaAdicional, Long responsavelId, Direcao direcao, String atestante, LocalDate dataAteste,
                       String observacao, List<ResultadoInformado> resultados, List<DescontoInformado> descontosMulta) {
    }

    record DescontoInformado(Long processoId, BigDecimal valor) {
    }

    @Transactional(readOnly = true)
    List<Ateste> atestes(Long contratoId) {
        contrato(contratoId);
        return atestes.findAllByContratoIdOrderByCompetenciaDescIdDesc(contratoId);
    }

    @Transactional(readOnly = true)
    Ateste ateste(Long id) {
        return atestes.findById(id).filter(a -> a.getContrato() != null)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Ateste não encontrado."));
    }

    Ateste incluirAteste(Long contratoId, DadosAteste d) {
        Contrato c = contrato(contratoId);
        exigirTipoDocumento(d, null);
        exigirDocumentoUnico(contratoId, d, -1L);
        return atestes.save(new Ateste(c, dados(c, d, null, -1L), hoje()));
    }

    Ateste alterarAteste(Long id, DadosAteste d) {
        Ateste a = ateste(id);
        exigirTipoDocumento(d, a.getTipoDocumento());
        exigirDocumentoUnico(a.getContrato().getId(), d, id);
        a.alterar(dados(a.getContrato(), d, a.getAtestadoPorDirecao(), id), hoje());
        return a;
    }

    /** O tipo precisa estar na lista (Tabelas, Listas do sistema) hoje ou na emissão do documento. */
    private void exigirTipoDocumento(DadosAteste d, String anterior) {
        listas.exigir(ListaSistema.DOCUMENTO_PAGAMENTO, d.tipoDocumento(), anterior, d.dataEmissao(),
                "Este tipo de documento não está em uso (Tabelas, Listas do sistema).");
    }

    private void exigirDocumentoUnico(Long contratoId, DadosAteste d, Long id) {
        if (atestes.existsByContratoIdAndTipoDocumentoAndNumeroDocumentoAndIdNot(contratoId, d.tipoDocumento(),
                d.numeroDocumento().trim(), id)) {
            throw new RegraNegocioException("Este documento já tem ateste neste contrato.");
        }
    }

    Ateste atestar(Long id) {
        trava.doAteste(id);
        Ateste a = ateste(id);
        a.atestar(indicadores.findAllByContratoIdOrderByIdAsc(a.getContrato().getId()).stream()
                .filter(IndicadorImr::isAtivo).toList());
        ligarPagamentosSemAteste(a, pagamentos.doContrato(a.getContrato().getId()));
        atualizarMultas(a);
        return a;
    }

    Ateste reabrirAteste(Long id) {
        trava.doAteste(id);
        Ateste a = ateste(id);
        exigirSemExecucao(id, Area.CONTRATOS);
        a.reabrir();
        atualizarMultas(a);
        return a;
    }

    /** Recalcula a situação das multas lançadas no ateste (quitada quando os atestes fechados somam o valor). */
    private void atualizarMultas(Ateste a) {
        atestes.flush();
        a.getDescontosMulta().forEach(d -> d.getProcesso().atualizarDescontado(descontado(d.getProcesso())));
    }

    /** Multa já descontada em atestes fechados. */
    @Transactional(readOnly = true)
    BigDecimal descontado(ProcessoSancionatorio p) {
        return atestes.somaDescontosAtestados(p.getId());
    }

    /** Quanto da multa ainda falta lançar em ateste (zero se não é cobrada por desconto). */
    @Transactional(readOnly = true)
    BigDecimal saldoMulta(ProcessoSancionatorio p) {
        if (!p.multaADescontar()) {
            return BigDecimal.ZERO;
        }
        return p.getValorMulta().subtract(descontado(p)).max(BigDecimal.ZERO);
    }

    void excluirAteste(Long id) {
        trava.doAteste(id);
        Ateste a = ateste(id);
        liberarExclusao(a, Area.CONTRATOS);
        List<ProcessoSancionatorio> multas = a.getDescontosMulta().stream().map(Ateste.DescontoMulta::getProcesso).toList();
        atestes.delete(a);
        atestes.flush();
        multas.forEach(p -> p.atualizarDescontado(descontado(p)));
    }

    /** Fatura atestada ou já paga só o Administrador Geral exclui; os pagamentos ficam, sem ateste. */
    private void liberarExclusao(Ateste a, Area area) {
        List<Pagamento> pagos = pagamentos.findAllByAtesteId(a.getId());
        boolean liquidada = !notas.findAllByAtesteId(a.getId()).isEmpty();
        if (a.getSituacao() == Ateste.Situacao.ATESTADO || !pagos.isEmpty() || liquidada) {
            Liberacao.exigir(Trava.ATESTE_PAGO, area, pagos.isEmpty()
                            ? liquidada ? "Esta fatura tem nota de lançamento e não pode ser excluída."
                            : "Fatura já atestada. Para mudar, peça a reabertura do ateste."
                            : "Esta fatura tem pagamento no histórico e não pode ser excluída.",
                    "A fatura " + a.getNumeroDocumento() + (a.getSituacao() == Ateste.Situacao.ATESTADO ? " já foi atestada"
                            : pagos.isEmpty() ? " tem nota de lançamento" : " tem pagamento")
                            + (liquidada ? ". As notas de lançamento dela ficam sem ateste" : "") + (pagos.isEmpty() ? "." : ": o que foi pago por ela fica como pagamento sem ateste."));
        }
        pagos.forEach(g -> g.ligarAteste(null));
        notas.findAllByAtesteId(a.getId()).forEach(n -> n.ligarAteste(null));
        pagamentos.flush();
    }

    /**
     * Pagamento liberado antes do ateste pelo Administrador Geral se liga à fatura quando ela é atestada: sem isso, a
     * mesma fatura poderia ser paga de novo.
     */
    private void ligarPagamentosSemAteste(Ateste a, List<Pagamento> doDono) {
        BigDecimal liquidado = notas.findAllByAtesteId(a.getId()).stream().map(NotaLancamento::getValor)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (liquidado.compareTo(a.getValorAtestado()) > 0) {
            throw new RegraNegocioException("Já foram liquidados " + Formatos.moeda(liquidado) + " da fatura "
                    + a.getNumeroDocumento() + ", mais que o valor atestado (" + Formatos.moeda(a.getValorAtestado())
                    + "). Estorne a diferença na nota de lançamento antes de atestar.");
        }
        doDono.stream().filter(g -> g.getAtesteId() == null && g.getTipoDocumento().equals(a.getTipoDocumento())
                && g.getNumeroDocumento().equalsIgnoreCase(a.getNumeroDocumento())).forEach(g -> g.ligarAteste(a.getId()));
        BigDecimal pago = doDono.stream().filter(g -> a.getId().equals(g.getAtesteId())).map(Pagamento::getValorPago)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (pago.compareTo(a.getValorAPagar()) > 0) {
            throw new RegraNegocioException("Já foram pagos " + Formatos.moeda(pago) + " da fatura " + a.getNumeroDocumento()
                    + ", mais que o valor a pagar deste ateste (" + Formatos.moeda(a.getValorAPagar())
                    + "). Estorne a diferença em Execução financeira antes de atestar.");
        }
    }

    private void exigirSemExecucao(Long atesteId, Area area) {
        if (pagamentos.atestePago(atesteId)) {
            Liberacao.exigir(Trava.ATESTE_PAGO, area, "Esta fatura já tem pagamento registrado. Para mudar o ateste, "
                    + "estorne antes o pagamento em Execução financeira.", "Esta fatura já tem pagamento registrado. "
                    + "Enquanto o ateste estiver reaberto, o pagamento fica sem ateste.");
        } else {
            notas.findAllByAtesteId(atesteId).stream().filter(n -> n.getValor().signum() > 0).findFirst().ifPresent(n ->
                    Liberacao.exigir(Trava.ATESTE_PAGO, area, "Esta fatura já foi liquidada na nota " + n.numeroFormatado()
                            + ". Para mudar o ateste, estorne antes a nota em Execução financeira.", "Esta fatura já foi "
                            + "liquidada na nota " + n.numeroFormatado() + ". Enquanto o ateste estiver reaberto, a "
                            + "liquidação fica sem ateste."));
        }
    }

    // ---------- Atestes da despesa sem contrato (sem IMR, multas nem fiscal designado) ----------

    private DespesaSemContrato despesa(Long id) {
        return despesas.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Despesa sem contrato não encontrada."));
    }

    private Ateste atesteDaDespesa(Long despesaId, Long id) {
        return atestes.findById(id).filter(a -> a.getDespesa() != null && a.getDespesa().getId().equals(despesaId))
                .orElseThrow(() -> new RecursoNaoEncontradoException("Ateste não encontrado."));
    }

    @Transactional(readOnly = true)
    List<Ateste> atestesDaDespesa(Long despesaId) {
        despesa(despesaId);
        return atestes.findAllByDespesaIdOrderByCompetenciaDescIdDesc(despesaId);
    }

    Ateste incluirAtesteDespesa(Long despesaId, DadosAteste d) {
        DespesaSemContrato despesa = despesa(despesaId);
        exigirTipoDocumento(d, null);
        exigirDocumentoUnicoNaDespesa(despesaId, d, -1L);
        return atestes.save(new Ateste(despesa, dadosDespesa(d), hoje()));
    }

    Ateste alterarAtesteDespesa(Long despesaId, Long id, DadosAteste d) {
        Ateste a = atesteDaDespesa(despesaId, id);
        exigirTipoDocumento(d, a.getTipoDocumento());
        exigirDocumentoUnicoNaDespesa(despesaId, d, id);
        a.alterar(dadosDespesa(d), hoje());
        return a;
    }

    Ateste atestarDespesa(Long despesaId, Long id) {
        trava.doAteste(id);
        Ateste a = atesteDaDespesa(despesaId, id);
        a.atestar(List.of());
        ligarPagamentosSemAteste(a, pagamentos.daDespesa(despesaId));
        return a;
    }

    Ateste reabrirAtesteDespesa(Long despesaId, Long id) {
        trava.doAteste(id);
        Ateste a = atesteDaDespesa(despesaId, id);
        exigirSemExecucao(id, Area.DESPESAS);
        a.reabrir();
        return a;
    }

    void excluirAtesteDespesa(Long despesaId, Long id) {
        trava.doAteste(id);
        Ateste a = atesteDaDespesa(despesaId, id);
        liberarExclusao(a, Area.DESPESAS);
        atestes.delete(a);
    }

    private void exigirDocumentoUnicoNaDespesa(Long despesaId, DadosAteste d, Long id) {
        if (atestes.existsByDespesaIdAndTipoDocumentoAndNumeroDocumentoAndIdNot(despesaId, d.tipoDocumento(),
                d.numeroDocumento().trim(), id)) {
            throw new RegraNegocioException("Este documento já tem ateste nesta despesa.");
        }
    }

    private static Ateste.Dados dadosDespesa(DadosAteste d) {
        return new Ateste.Dados(d.competencia(), d.tipoDocumento(), d.numeroDocumento(), d.dataEmissao(),
                d.valorDocumento(), d.glosaAdicional(), d.motivoGlosaAdicional(), null, null, d.atestante(),
                d.dataAteste(), d.observacao(), List.of(), List.of());
    }

    private Ateste.Dados dados(Contrato c, DadosAteste d, String direcaoAnterior, Long atesteId) {
        List<Ateste.Resultado> resultados = new ArrayList<>();
        Set<Long> vistos = new HashSet<>();
        for (ResultadoInformado r : d.resultados() == null ? List.<ResultadoInformado>of() : d.resultados()) {
            if (r.resultado() == null) {
                continue;
            }
            IndicadorImr i = indicador(r.indicadorId());
            if (!i.getContrato().getId().equals(c.getId())) {
                throw new RegraNegocioException("O indicador \"" + i.getNome() + "\" não é deste contrato.");
            }
            if (!vistos.add(i.getId())) {
                throw new RegraNegocioException("O indicador \"" + i.getNome() + "\" foi informado duas vezes.");
            }
            resultados.add(new Ateste.Resultado(i, r.resultado(), r.justificativa()));
        }
        return new Ateste.Dados(d.competencia(), d.tipoDocumento(), d.numeroDocumento(), d.dataEmissao(),
                d.valorDocumento(), d.glosaAdicional(), d.motivoGlosaAdicional(),
                d.responsavelId() == null ? null : responsavel(d.responsavelId()),
                autorDirecao(d.direcao(), d.responsavelId(), direcaoAnterior), null, d.dataAteste(), d.observacao(),
                resultados, descontos(c, d.descontosMulta(), atesteId));
    }

    /** Desconto de multa lançado na fatura: multa aplicada, deste contrato, cobrada por desconto e sem passar do saldo. */
    private List<Ateste.DescontoMulta> descontos(Contrato c, List<DescontoInformado> informados, Long atesteId) {
        List<Ateste.DescontoMulta> lista = new ArrayList<>();
        Set<Long> vistos = new HashSet<>();
        for (DescontoInformado di : informados == null ? List.<DescontoInformado>of() : informados) {
            if (di.valor() == null || di.valor().signum() == 0) {
                continue;
            }
            ProcessoSancionatorio p = processo(di.processoId());
            String nome = "A multa do processo " + (p.getProcessoAdministrativo() == null ? "" : p.getProcessoAdministrativo() + " ");
            if (!p.getContrato().getId().equals(c.getId())) {
                throw new RegraNegocioException(nome + "não é deste contrato.");
            }
            if (!vistos.add(p.getId())) {
                throw new RegraNegocioException(nome + "foi informada duas vezes.");
            }
            if (di.valor().signum() < 0) {
                throw new RegraNegocioException("O desconto da multa não pode ser negativo.");
            }
            if (!c.isDescontoMultaFaturamento()) {
                throw new RegraNegocioException("O contrato não prevê desconto da multa no faturamento.");
            }
            if (!p.sancaoEmVigor() || p.getValorMulta() == null
                    || p.getFormaCobrancaMulta() != ProcessoSancionatorio.FormaCobranca.DESCONTO_PAGAMENTO) {
                throw new RegraNegocioException(nome + "não está aplicada para desconto no pagamento.");
            }
            BigDecimal saldo = p.getValorMulta().subtract(atestes.somaDescontosOutrosAtestes(p.getId(), atesteId));
            if (di.valor().compareTo(saldo) > 0) {
                throw new RegraNegocioException(nome + "tem saldo de " + Formatos.moeda(saldo.max(BigDecimal.ZERO))
                        + " a descontar (já lançado em outros atestes).");
            }
            lista.add(new Ateste.DescontoMulta(p, di.valor()));
        }
        return lista;
    }

    // ---------- Processos sancionatórios ----------

    record DadosProcesso(Long fornecedorId, String processoAdministrativo, LocalDate dataAbertura,
                         ProcessoSancionatorio.Infracao infracao, ProcessoSancionatorio.Sancao sancaoProposta,
                         String descricaoFatos, LocalDate dataNotificacao, LocalDate dataDefesa,
                         ProcessoSancionatorio.Decisao decisao, LocalDate dataDecisao, String fundamentoDecisao,
                         ProcessoSancionatorio.Sancao sancaoAplicada, BigDecimal valorMulta, Integer prazoMeses,
                         LocalDate dataInicioEfeitos, LocalDate dataPublicacao, LocalDate dataIntimacaoDecisao,
                         LocalDate dataRecurso, ProcessoSancionatorio.ResultadoRecurso resultadoRecurso,
                         LocalDate dataJulgamentoRecurso, ProcessoSancionatorio.FormaCobranca formaCobrancaMulta,
                         ProcessoSancionatorio.SituacaoMulta situacaoMulta, LocalDate dataRegistroCadastro,
                         String observacao, List<Long> ocorrenciaIds) {
    }

    @Transactional(readOnly = true)
    List<ProcessoSancionatorio> processos(Long contratoId) {
        contrato(contratoId);
        return processos.findAllByContratoIdOrderByDataAberturaDescIdDesc(contratoId);
    }

    @Transactional(readOnly = true)
    ProcessoSancionatorio processo(Long id) {
        return processos.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Processo sancionatório não encontrado."));
    }

    @Transactional(readOnly = true)
    List<Ocorrencia> ocorrenciasDoProcesso(Long processoId) {
        return ocorrencias.findAllByProcessoSancionatorioIdOrderByNumeroAsc(processoId);
    }

    ProcessoSancionatorio incluirProcesso(Long contratoId, DadosProcesso d) {
        Contrato c = contrato(contratoId);
        ProcessoSancionatorio p = processos.save(new ProcessoSancionatorio(c, dados(d), hoje(), regrasSancao));
        vincularOcorrencias(p, d.ocorrenciaIds());
        return p;
    }

    ProcessoSancionatorio alterarProcesso(Long id, DadosProcesso d) {
        ProcessoSancionatorio p = processo(id);
        p.alterar(dados(d), hoje(), regrasSancao);
        vincularOcorrencias(p, d.ocorrenciaIds());
        p.atualizarDescontado(descontado(p));
        return p;
    }

    void excluirProcesso(Long id) {
        ProcessoSancionatorio p = processo(id);
        if (p.getDecisao() != null) {
            Liberacao.exigir(Trava.PROCESSO_DECIDIDO, Area.CONTRATOS, "Processo já decidido não pode ser excluído.",
                    "Este processo já foi decidido: a sanção sai do histórico do fornecedor no GRP.");
        }
        if (atestes.existsDescontoDoProcesso(id)) {
            throw new RegraNegocioException("A multa deste processo já foi lançada em ateste. Retire o desconto antes.");
        }
        vincularOcorrencias(p, List.of());
        ocorrencias.flush();
        processos.delete(p);
    }

    private void vincularOcorrencias(ProcessoSancionatorio p, List<Long> ids) {
        Set<Long> novos = new HashSet<>(ids == null ? List.of() : ids);
        for (Ocorrencia o : ocorrencias.findAllByProcessoSancionatorioIdOrderByNumeroAsc(p.getId())) {
            if (!novos.remove(o.getId())) {
                o.vincular(null);
            }
        }
        for (Long oid : novos) {
            Ocorrencia o = ocorrencia(oid);
            if (!o.getContrato().getId().equals(p.getContrato().getId())) {
                throw new RegraNegocioException("A ocorrência " + o.numeroFormatado() + " não é deste contrato.");
            }
            if (o.getProcessoSancionatorio() != null && !o.getProcessoSancionatorio().getId().equals(p.getId())) {
                throw new RegraNegocioException("A ocorrência " + o.numeroFormatado() + " já está em outro processo sancionatório.");
            }
            o.vincular(p);
        }
    }

    private ProcessoSancionatorio.Dados dados(DadosProcesso d) {
        Fornecedor f = fornecedores.findById(d.fornecedorId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Fornecedor não encontrado."));
        return new ProcessoSancionatorio.Dados(f, d.processoAdministrativo(), d.dataAbertura(), d.infracao(),
                d.sancaoProposta(), d.descricaoFatos(), d.dataNotificacao(), d.dataDefesa(), d.decisao(),
                d.dataDecisao(), d.fundamentoDecisao(), d.sancaoAplicada(), d.valorMulta(), d.prazoMeses(),
                d.dataInicioEfeitos(), d.dataPublicacao(), d.dataIntimacaoDecisao(), d.dataRecurso(),
                d.resultadoRecurso(), d.dataJulgamentoRecurso(), d.formaCobrancaMulta(), d.situacaoMulta(),
                d.dataRegistroCadastro(), d.observacao());
    }
}
