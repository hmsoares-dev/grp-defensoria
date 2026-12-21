package br.gov.sp.defensoria.grp.contratos.fiscalizacao;

import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.contratos.dominio.Contrato;
import br.gov.sp.defensoria.grp.contratos.dominio.Fornecedor;
import br.gov.sp.defensoria.grp.contratos.dominio.Responsavel;
import br.gov.sp.defensoria.grp.contratos.dominio.TipoDocumentoPagamento;
import br.gov.sp.defensoria.grp.contratos.infra.ContratoRepository;
import br.gov.sp.defensoria.grp.contratos.infra.FornecedorRepository;
import br.gov.sp.defensoria.grp.contratos.infra.ResponsavelRepository;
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
    private final Clock relogio;

    FiscalizacaoService(ContratoRepository contratos, ResponsavelRepository responsaveis,
                        FornecedorRepository fornecedores, OcorrenciaRepository ocorrencias,
                        IndicadorImrRepository indicadores, AtesteRepository atestes,
                        ProcessoSancionatorioRepository processos, Optional<Clock> relogio) {
        this.contratos = contratos;
        this.responsaveis = responsaveis;
        this.fornecedores = fornecedores;
        this.ocorrencias = ocorrencias;
        this.indicadores = indicadores;
        this.atestes = atestes;
        this.processos = processos;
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

    // ---------- Ocorrências ----------

    record DadosOcorrencia(Ocorrencia.Tipo tipo, Ocorrencia.Gravidade gravidade, LocalDate dataOcorrencia,
                           String assunto, String descricao, Long responsavelId, LocalDate prazoRegularizacao,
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
        return ocorrencias.save(new Ocorrencia(c, ocorrencias.ultimoNumero(contratoId) + 1, dados(d), hoje()));
    }

    Ocorrencia alterarOcorrencia(Long id, DadosOcorrencia d) {
        Ocorrencia o = ocorrencia(id);
        o.alterar(dados(d), hoje());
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

    private Ocorrencia.Dados dados(DadosOcorrencia d) {
        return new Ocorrencia.Dados(d.tipo(), d.gravidade(), d.dataOcorrencia(), d.assunto(), d.descricao(),
                responsavel(d.responsavelId()), d.prazoRegularizacao(), d.dataCiencia(), d.resposta(), d.dataResposta(),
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

    // ---------- Atestes ----------

    record ResultadoInformado(Long indicadorId, BigDecimal resultado, String justificativa) {
    }

    record DadosAteste(LocalDate competencia, TipoDocumentoPagamento tipoDocumento, String numeroDocumento,
                       LocalDate dataEmissao, BigDecimal valorDocumento, BigDecimal glosaAdicional,
                       String motivoGlosaAdicional, Long responsavelId, LocalDate dataAteste, String observacao,
                       List<ResultadoInformado> resultados) {
    }

    @Transactional(readOnly = true)
    List<Ateste> atestes(Long contratoId) {
        contrato(contratoId);
        return atestes.findAllByContratoIdOrderByCompetenciaDescIdDesc(contratoId);
    }

    @Transactional(readOnly = true)
    Ateste ateste(Long id) {
        return atestes.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Ateste não encontrado."));
    }

    Ateste incluirAteste(Long contratoId, DadosAteste d) {
        Contrato c = contrato(contratoId);
        exigirDocumentoUnico(contratoId, d, -1L);
        return atestes.save(new Ateste(c, dados(c, d), hoje()));
    }

    Ateste alterarAteste(Long id, DadosAteste d) {
        Ateste a = ateste(id);
        exigirDocumentoUnico(a.getContrato().getId(), d, id);
        a.alterar(dados(a.getContrato(), d), hoje());
        return a;
    }

    private void exigirDocumentoUnico(Long contratoId, DadosAteste d, Long id) {
        if (atestes.existsByContratoIdAndTipoDocumentoAndNumeroDocumentoAndIdNot(contratoId, d.tipoDocumento(),
                d.numeroDocumento().trim(), id)) {
            throw new RegraNegocioException("Este documento já tem ateste neste contrato.");
        }
    }

    Ateste atestar(Long id) {
        Ateste a = ateste(id);
        a.atestar(indicadores.findAllByContratoIdOrderByIdAsc(a.getContrato().getId()).stream()
                .filter(IndicadorImr::isAtivo).toList());
        return a;
    }

    Ateste reabrirAteste(Long id) {
        Ateste a = ateste(id);
        a.reabrir();
        return a;
    }

    void excluirAteste(Long id) {
        Ateste a = ateste(id);
        a.exigirRascunho();
        atestes.delete(a);
    }

    private Ateste.Dados dados(Contrato c, DadosAteste d) {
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
                d.responsavelId() == null ? null : responsavel(d.responsavelId()), d.dataAteste(), d.observacao(),
                resultados);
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
        ProcessoSancionatorio p = processos.save(new ProcessoSancionatorio(c, dados(d), hoje()));
        vincularOcorrencias(p, d.ocorrenciaIds());
        return p;
    }

    ProcessoSancionatorio alterarProcesso(Long id, DadosProcesso d) {
        ProcessoSancionatorio p = processo(id);
        p.alterar(dados(d), hoje());
        vincularOcorrencias(p, d.ocorrenciaIds());
        return p;
    }

    void excluirProcesso(Long id) {
        ProcessoSancionatorio p = processo(id);
        if (p.getDecisao() != null) {
            throw new RegraNegocioException("Processo já decidido não pode ser excluído.");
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
