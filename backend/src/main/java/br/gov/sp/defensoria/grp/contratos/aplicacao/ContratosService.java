package br.gov.sp.defensoria.grp.contratos.aplicacao;

import br.gov.sp.defensoria.grp.comum.ArquivoRecebido;
import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.UnidadeGestora;
import br.gov.sp.defensoria.grp.comum.UnidadeGestoraRepository;
import br.gov.sp.defensoria.grp.contratos.dominio.Aditivo;
import br.gov.sp.defensoria.grp.contratos.dominio.Anexo;
import br.gov.sp.defensoria.grp.contratos.dominio.FaixasVencimento;
import br.gov.sp.defensoria.grp.contratos.dominio.ProcessoFinanceiro;
import br.gov.sp.defensoria.grp.contratos.dominio.Contrato;
import br.gov.sp.defensoria.grp.comum.Documento;
import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegrasDoSistema;
import br.gov.sp.defensoria.grp.contratos.dominio.EspecieAditivo;
import br.gov.sp.defensoria.grp.contratos.dominio.FormaContratacao;
import br.gov.sp.defensoria.grp.contratos.dominio.Fornecedor;
import br.gov.sp.defensoria.grp.contratos.dominio.GarantiaVigente;
import br.gov.sp.defensoria.grp.contratos.dominio.ItemApoio;
import br.gov.sp.defensoria.grp.contratos.dominio.PapelResponsavel;
import br.gov.sp.defensoria.grp.contratos.dominio.Responsavel;
import br.gov.sp.defensoria.grp.contratos.dominio.SituacaoContrato;
import br.gov.sp.defensoria.grp.contratos.dominio.TipoItemApoio;
import br.gov.sp.defensoria.grp.contratos.dominio.UnidadePrazo;
import br.gov.sp.defensoria.grp.contratos.infra.AditivoRepository;
import br.gov.sp.defensoria.grp.contratos.infra.AnexoRepository;
import br.gov.sp.defensoria.grp.contratos.infra.ContratoFiltros;
import br.gov.sp.defensoria.grp.contratos.infra.ContratoRepository;
import br.gov.sp.defensoria.grp.contratos.infra.FornecedorRepository;
import br.gov.sp.defensoria.grp.contratos.infra.ItemApoioRepository;
import br.gov.sp.defensoria.grp.contratos.infra.ResponsavelRepository;
import br.gov.sp.defensoria.grp.orcamento.OrcamentoParaContratos;
import br.gov.sp.defensoria.grp.orcamento.OrcamentoParaContratos.NaturezaDespesa;
import br.gov.sp.defensoria.grp.unidades.UnidadesDaDefensoria;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.AuditorAware;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Módulo de Contratos: tabelas de apoio, fornecedores, contratos, aditivos/reajustes, gestores/fiscais e anexos. */
@Service
@Transactional
public class ContratosService {

    /** Tamanho máximo de um anexo (o mesmo limite do multipart no application.yml). */

    private final ContratoRepository contratos;
    private final FornecedorRepository fornecedores;
    private final ItemApoioRepository apoio;
    private final ResponsavelRepository responsaveis;
    private final AnexoRepository anexos;
    private final AditivoRepository aditivos;
    private final UnidadeGestoraRepository unidades;
    private final OrcamentoParaContratos orcamento;
    private final AuditorAware<String> auditor;
    private final RegrasDoSistema regras;
    private final UnidadesDaDefensoria unidadesDaDefensoria;
    private final Clock relogio;

    public ContratosService(ContratoRepository contratos, FornecedorRepository fornecedores, ItemApoioRepository apoio,
                            ResponsavelRepository responsaveis, AnexoRepository anexos, AditivoRepository aditivos,
                            UnidadeGestoraRepository unidades, OrcamentoParaContratos orcamento,
                            AuditorAware<String> auditor, RegrasDoSistema regras, UnidadesDaDefensoria unidadesDaDefensoria,
                            Optional<Clock> relogio) {
        this.unidadesDaDefensoria = unidadesDaDefensoria;
        this.regras = regras;
        this.contratos = contratos;
        this.fornecedores = fornecedores;
        this.apoio = apoio;
        this.responsaveis = responsaveis;
        this.anexos = anexos;
        this.aditivos = aditivos;
        this.unidades = unidades;
        this.orcamento = orcamento;
        this.auditor = auditor;
        this.relogio = relogio.orElse(Clock.systemDefaultZone());
    }

    public LocalDate hoje() {
        return LocalDate.now(relogio);
    }

    /** Faixas do aviso de vencimento que valem hoje. */
    @Transactional(readOnly = true)
    public FaixasVencimento faixasVencimento() {
        return FaixasVencimento.deContratos(r -> regras.inteiro(r, hoje()));
    }

    /** Faixas do aviso de vencimento da garantia que valem hoje. */
    @Transactional(readOnly = true)
    public FaixasVencimento faixasGarantia() {
        return FaixasVencimento.deGarantias(r -> regras.inteiro(r, hoje()));
    }

    /** Garantia que cada contrato tem hoje, por id; contrato sem garantia (ou já devolvida) não aparece. */
    @Transactional(readOnly = true)
    public Map<Long, GarantiaVigente> garantias(Collection<Contrato> lista) {
        if (lista.isEmpty()) {
            return Map.of();
        }
        LocalDate hoje = hoje();
        Map<Long, List<Aditivo>> comGarantia = aditivos
                .findAllByContratoIdInAndComGarantiaTrue(lista.stream().map(Contrato::getId).toList()).stream()
                .collect(Collectors.groupingBy(a -> a.getContrato().getId()));
        Map<Long, GarantiaVigente> garantias = new HashMap<>();
        for (Contrato c : lista) {
            GarantiaVigente g = GarantiaVigente.de(c, comGarantia.getOrDefault(c.getId(), List.of()), hoje);
            if (g != null) {
                garantias.put(c.getId(), g);
            }
        }
        return garantias;
    }

    // ---------- Tabelas de apoio ----------

    @Transactional(readOnly = true)
    public List<ItemApoio> itensApoio(TipoItemApoio tipo) {
        return apoio.findAllByTipoOrderByDescricaoAsc(tipo);
    }

    public ItemApoio incluirItemApoio(TipoItemApoio tipo, String descricao) {
        if (apoio.existsByTipoAndDescricaoIgnoreCase(tipo, descricao.trim())) {
            throw new RegraNegocioException("Já existe " + tipo.nome() + " com essa descrição.");
        }
        return apoio.save(new ItemApoio(tipo, descricao));
    }

    public ItemApoio alterarItemApoio(Long id, String descricao, boolean ativo) {
        ItemApoio item = itemApoio(id);
        if (apoio.existsByTipoAndDescricaoIgnoreCaseAndIdNot(item.getTipo(), descricao.trim(), id)) {
            throw new RegraNegocioException("Já existe " + item.getTipo().nome() + " com essa descrição.");
        }
        item.alterar(descricao, ativo);
        return item;
    }

    /** Exclui o item se nenhum registro o usa; em uso, só pode ser desativado. */
    public void excluirItemApoio(Long id) {
        ItemApoio item = itemApoio(id);
        try {
            apoio.delete(item);
            apoio.flush();
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            throw new RegraNegocioException("Este item já é usado em registros do sistema e não pode ser excluído. "
                    + "Desmarque \"Ativo\" para que ele não apareça mais nas escolhas.");
        }
    }

    private ItemApoio itemApoio(Long id) {
        return apoio.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Item não encontrado."));
    }

    private ItemApoio itemOuNulo(Long id) {
        return id == null ? null : itemApoio(id);
    }

    // ---------- Fornecedores ----------

    @Transactional(readOnly = true)
    public List<Fornecedor> pesquisarFornecedores(String termo, boolean somenteAtivos) {
        String t = termo == null ? "" : termo.trim();
        return fornecedores.pesquisar(t, Documento.somenteAlfanumericos(t), somenteAtivos);
    }

    @Transactional(readOnly = true)
    public Fornecedor fornecedor(Long id) {
        return fornecedores.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Fornecedor não encontrado."));
    }

    public Fornecedor incluirFornecedor(Fornecedor.Dados d) {
        Fornecedor f = new Fornecedor(d);
        if (fornecedores.existsByDocumento(f.getDocumento())) {
            throw new RegraNegocioException("Já existe fornecedor com esse " + rotuloDocumento(f) + ".");
        }
        return fornecedores.save(f);
    }

    public Fornecedor alterarFornecedor(Long id, Fornecedor.Dados d) {
        Fornecedor f = fornecedor(id);
        f.alterar(d);
        if (fornecedores.existsByDocumentoAndIdNot(f.getDocumento(), id)) {
            throw new RegraNegocioException("Já existe fornecedor com esse " + rotuloDocumento(f) + ".");
        }
        return f;
    }

    private static String rotuloDocumento(Fornecedor f) {
        return f.getTipoPessoa().name().equals("JURIDICA") ? "CNPJ" : "CPF";
    }

    // ---------- Contratos ----------

    /** Dados do formulário do contrato, com as referências por id. */
    public record DadosContrato(Long unidadeGestoraId, int numero, int ano, String processoAdministrativo,
                                SituacaoContrato situacao,
                                String objeto, String justificativa, Long naturezaDespesaId, Long classificacaoId,
                                boolean rateioCentrosCusto, FormaContratacao formaContratacao, Long modalidadeId,
                                String numeroLicitacao, Long fundamentacaoId, Long dispositivoLegalId,
                                BigDecimal valorOriginal, String assinadoPor, LocalDate dataAssinatura,
                                LocalDate dataPublicacao, LocalDate dataInicioVigencia, LocalDate dataOrdemServico,
                                int prazoVigencia, UnidadePrazo unidadePrazo, boolean comReajuste,
                                Long indiceReajusteId, Integer mesReajuste, LocalDate dataReajuste,
                                boolean comGarantia, BigDecimal garantiaPercentual, Long garantiaModalidadeId,
                                LocalDate garantiaDataRecebimento, LocalDate garantiaDataValidade,
                                boolean garantiaComDevolucao, LocalDate garantiaDataDevolucao,
                                List<Long> fornecedorIds, List<Long> centroCustoIds, boolean reforma) {
    }

    @Transactional(readOnly = true)
    public List<Contrato> pesquisar(ContratoFiltros filtros) {
        return contratos.findAll(filtros.especificacao(hoje()),
                Sort.by("dataFinalAtual").ascending().and(Sort.by("ano", "numero")));
    }

    @Transactional(readOnly = true)
    public Contrato contrato(Long id) {
        return contratos.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Contrato não encontrado."));
    }

    public Contrato incluirContrato(DadosContrato d) {
        Contrato.Dados dados = resolver(d);
        exigirUgDeContratos(dados.unidadeGestora());
        if (contratos.existsByUnidadeGestoraIdAndNumeroAndAno(d.unidadeGestoraId(), d.numero(), (short) d.ano())) {
            throw new RegraNegocioException("Já existe o contrato " + d.numero() + "/" + d.ano() + " nessa Unidade Gestora.");
        }
        return contratos.save(new Contrato(dados));
    }

    public Contrato alterarContrato(Long id, DadosContrato d) {
        Contrato c = contrato(id);
        Contrato.Dados dados = resolver(d);
        if (!c.getUnidadeGestora().getId().equals(d.unidadeGestoraId())) {
            exigirUgDeContratos(dados.unidadeGestora());
        }
        if (contratos.existsByUnidadeGestoraIdAndNumeroAndAnoAndIdNot(d.unidadeGestoraId(), d.numero(), (short) d.ano(), id)) {
            throw new RegraNegocioException("Já existe o contrato " + d.numero() + "/" + d.ano() + " nessa Unidade Gestora.");
        }
        c.alterar(dados);
        c.atualizarComAditivos(aditivos.findAllByContratoIdOrderByCriadoEmAscIdAsc(id));
        return c;
    }

    /** Nova escolha de UG: só as ativas e liberadas para Contratos (módulo Tabelas). */
    private static void exigirUgDeContratos(UnidadeGestora ug) {
        if (!ug.disponivelEm(UnidadeGestora.UsoModulo.CONTRATOS)) {
            throw new RegraNegocioException("A Unidade Gestora " + ug.getCodigo() + " não está liberada para Contratos.");
        }
    }

    private Contrato.Dados resolver(DadosContrato d) {
        UnidadeGestora ug = unidades.findById(d.unidadeGestoraId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Unidade Gestora não encontrada."));
        if (d.naturezaDespesaId() != null && orcamento.naturezaDespesa(d.naturezaDespesaId()).isEmpty()) {
            throw new RecursoNaoEncontradoException("Natureza de despesa não encontrada.");
        }
        List<Fornecedor> fs = d.fornecedorIds() == null ? List.of() : fornecedores.findAllById(d.fornecedorIds());
        if (d.fornecedorIds() != null && fs.size() != d.fornecedorIds().stream().distinct().count()) {
            throw new RecursoNaoEncontradoException("Fornecedor não encontrado.");
        }
        List<ItemApoio> centros = d.centroCustoIds() == null ? List.of() : apoio.findAllById(d.centroCustoIds());
        if (d.centroCustoIds() != null && centros.size() != d.centroCustoIds().stream().distinct().count()) {
            throw new RecursoNaoEncontradoException("Centro de custo não encontrado.");
        }
        exigirNaoFutura(d.dataInicioVigencia(), "início da vigência");
        exigirNaoFutura(d.dataAssinatura(), "assinatura");
        exigirNaoFutura(d.dataPublicacao(), "publicação");
        return new Contrato.Dados(ug, d.numero(), d.ano(), d.processoAdministrativo(), d.situacao(), d.objeto(), d.justificativa(), d.naturezaDespesaId(),
                itemOuNulo(d.classificacaoId()), d.rateioCentrosCusto(), d.formaContratacao(),
                itemOuNulo(d.modalidadeId()), d.numeroLicitacao(), itemOuNulo(d.fundamentacaoId()),
                itemOuNulo(d.dispositivoLegalId()), d.valorOriginal(), d.assinadoPor(), d.dataAssinatura(),
                d.dataPublicacao(), d.dataInicioVigencia(), d.dataOrdemServico(), d.prazoVigencia(),
                d.unidadePrazo(), d.comReajuste(), itemOuNulo(d.indiceReajusteId()), d.mesReajuste(),
                d.dataReajuste(), d.comGarantia(), d.garantiaPercentual(), itemOuNulo(d.garantiaModalidadeId()),
                d.garantiaDataRecebimento(), d.garantiaDataValidade(), d.garantiaComDevolucao(),
                d.garantiaDataDevolucao(), fs, centros, d.reforma());
    }

    /** Datas de início, assinatura e publicação do contrato não podem estar no futuro. */
    private void exigirNaoFutura(LocalDate data, String rotulo) {
        if (data != null && data.isAfter(hoje())) {
            throw new RegraNegocioException("A data de " + rotulo + " não pode ser futura.");
        }
    }

    /** Naturezas de despesa (módulo de Orçamento) dos contratos, por id. */
    @Transactional(readOnly = true)
    public Map<Long, NaturezaDespesa> naturezas(Collection<Contrato> lista) {
        var ids = lista.stream().map(Contrato::getNaturezaDespesaId).filter(i -> i != null).collect(Collectors.toSet());
        return ids.isEmpty() ? Map.of()
                : orcamento.naturezasDespesa(ids).stream().collect(Collectors.toMap(NaturezaDespesa::id, Function.identity()));
    }

    /** Limite de acréscimos (art. 125) no dia do acréscimo mais recente; sem acréscimo, o de hoje. */
    @Transactional(readOnly = true)
    public BigDecimal limiteAcrescimo(Contrato c, List<Aditivo> lista) {
        LocalDate data = lista.stream().filter(a -> a.getEspecie() == EspecieAditivo.ADITIVO && a.getValor().signum() > 0)
                .map(a -> a.getDataAssinatura() != null ? a.getDataAssinatura()
                        : a.getCriadoEm().atZone(relogio.getZone()).toLocalDate())
                .max(LocalDate::compareTo).orElse(hoje());
        return regras.numero(c.isReforma() ? RegraSistema.CONTRATO_ACRESCIMO_MAXIMO_REFORMA
                : RegraSistema.CONTRATO_ACRESCIMO_MAXIMO, data);
    }

    // ---------- Aditivos e reajustes ----------

    public record DadosAditivo(String nome, Long tipoAditivoId, Long indiceReajusteId, BigDecimal percentualIndice,
                               BigDecimal valor, LocalDate dataAssinatura, LocalDate dataPublicacao,
                               LocalDate dataInicioVigencia, Integer prazoVigencia, UnidadePrazo unidadePrazo,
                               boolean comGarantia, BigDecimal garantiaPercentual, BigDecimal garantiaValor,
                               Long garantiaModalidadeId, LocalDate garantiaDataRecebimento,
                               LocalDate garantiaDataValidade, boolean garantiaComDevolucao,
                               LocalDate garantiaDataDevolucao, String observacao) {
    }

    @Transactional(readOnly = true)
    public List<Aditivo> aditivos(Long contratoId) {
        contrato(contratoId);
        return aditivos.findAllByContratoIdOrderByCriadoEmAscIdAsc(contratoId);
    }

    public Aditivo incluirAditivo(Long contratoId, EspecieAditivo especie, DadosAditivo d) {
        Contrato c = contrato(contratoId);
        c.exigirVigente();
        Aditivo a = aditivos.save(new Aditivo(c, especie, dadosAditivo(d)));
        recalcular(c);
        return a;
    }

    public Aditivo alterarAditivo(Long id, DadosAditivo d) {
        Aditivo a = aditivo(id);
        a.alterar(dadosAditivo(d));
        recalcular(a.getContrato());
        return a;
    }

    public void excluirAditivo(Long id) {
        Aditivo a = aditivo(id);
        Contrato c = a.getContrato();
        aditivos.delete(a);
        aditivos.flush();
        recalcular(c);
    }

    private void recalcular(Contrato c) {
        aditivos.flush();
        c.atualizarComAditivos(aditivos.findAllByContratoIdOrderByCriadoEmAscIdAsc(c.getId()));
    }

    private Aditivo aditivo(Long id) {
        return aditivos.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Aditivo não encontrado."));
    }

    private Aditivo.Dados dadosAditivo(DadosAditivo d) {
        return new Aditivo.Dados(d.nome(), itemOuNulo(d.tipoAditivoId()), itemOuNulo(d.indiceReajusteId()),
                d.percentualIndice(), d.valor(), d.dataAssinatura(), d.dataPublicacao(), d.dataInicioVigencia(),
                d.prazoVigencia(), d.unidadePrazo(), d.comGarantia(), d.garantiaPercentual(), d.garantiaValor(),
                itemOuNulo(d.garantiaModalidadeId()), d.garantiaDataRecebimento(), d.garantiaDataValidade(), d.garantiaComDevolucao(),
                d.garantiaDataDevolucao(),
                d.observacao());
    }

    // ---------- Gestores e fiscais ----------

    public record DadosResponsavel(PapelResponsavel papel, boolean substituto, String nome, String identificacao,
                                   Long centroCustoId, Long unidadeId, String atoDesignacao, LocalDate dataInicio,
                                   LocalDate dataPublicacao, LocalDate dataFim) {
    }

    @Transactional(readOnly = true)
    public List<Responsavel> responsaveis(Long contratoId) {
        contrato(contratoId);
        return responsaveis.findAllByContratoIdOrderByPapelAscNomeAsc(contratoId);
    }

    public Responsavel incluirResponsavel(Long contratoId, DadosResponsavel d) {
        unidadesDaDefensoria.exigirUnidade(d.unidadeId(), null);
        Responsavel r = new Responsavel(contrato(contratoId), dadosResponsavel(d));
        exigirSemTitularNoPeriodo(r);
        return responsaveis.save(r);
    }

    public Responsavel alterarResponsavel(Long id, DadosResponsavel d) {
        Responsavel r = responsavel(id);
        unidadesDaDefensoria.exigirUnidade(d.unidadeId(), r.getUnidadeId());
        r.alterar(dadosResponsavel(d));
        exigirSemTitularNoPeriodo(r);
        return r;
    }

    /**
     * Gestor, fiscal técnico e fiscal administrativo: um titular (e um substituto) por vez. Para trocar, informe
     * o fim da designação anterior e inclua o novo a partir do dia seguinte; o anterior fica no histórico.
     */
    private void exigirSemTitularNoPeriodo(Responsavel r) {
        if (!r.getPapel().titularUnico()) {
            return;
        }
        for (Responsavel outro : responsaveis.findAllByContratoIdOrderByPapelAscNomeAsc(r.getContrato().getId())) {
            if (outro != r && !outro.getId().equals(r.getId()) && outro.getPapel() == r.getPapel()
                    && outro.isSubstituto() == r.isSubstituto() && outro.cruzaCom(r)) {
                throw new RegraNegocioException("Já há " + outro.descricaoPapel().toLowerCase() + " designado nesse período ("
                        + outro.getNome() + periodo(outro) + "). Informe o fim da designação anterior antes de incluir outra.");
            }
        }
    }

    private static String periodo(Responsavel r) {
        java.time.format.DateTimeFormatter f = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy");
        String de = r.getDataInicio() == null ? "" : " desde " + r.getDataInicio().format(f);
        String ate = r.getDataFim() == null ? ", sem data final" : " até " + r.getDataFim().format(f);
        return de + ate;
    }

    public void excluirResponsavel(Long id) {
        try {
            responsaveis.delete(responsavel(id));
            responsaveis.flush();
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            throw new RegraNegocioException("Este servidor já registrou ocorrências ou atestes neste contrato e não pode "
                    + "ser retirado. Informe a data final da designação: ele continua no histórico.");
        }
    }

    private Responsavel responsavel(Long id) {
        return responsaveis.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Gestor/fiscal não encontrado."));
    }

    private Responsavel.Dados dadosResponsavel(DadosResponsavel d) {
        return new Responsavel.Dados(d.papel(), d.substituto(), d.nome(), d.identificacao(),
                itemOuNulo(d.centroCustoId()), d.unidadeId(), d.atoDesignacao(), d.dataInicio(), d.dataPublicacao(), d.dataFim());
    }

    // ---------- Anexos ----------

    @Transactional(readOnly = true)
    public List<Anexo> anexos(Long contratoId) {
        contrato(contratoId);
        return anexos.findAllByContratoIdOrderByCriadoEmDesc(contratoId);
    }

    public Anexo incluirAnexo(Long contratoId, String titulo, Long tipoAnexoId, String nomeArquivo,
                              byte[] conteudo) {
        return incluirAnexo(contrato(contratoId), titulo, tipoAnexoId, nomeArquivo, conteudo);
    }

    /** Anexo de um contrato ou de uma despesa sem contrato. */
    public Anexo incluirAnexo(ProcessoFinanceiro origem, String titulo, Long tipoAnexoId, String nomeArquivo,
                              byte[] conteudo) {
        regras.conferirTamanho(origem instanceof Contrato ? RegraSistema.ARQUIVO_CONTRATOS : RegraSistema.ARQUIVO_DESPESAS,
                conteudo);
        ArquivoRecebido a = ArquivoRecebido.conferir(nomeArquivo, conteudo);
        return anexos.save(new Anexo(origem, titulo, itemApoio(tipoAnexoId), a.nome(), a.tipoConteudo(), a.conteudo()));
    }

    @Transactional(readOnly = true)
    public Anexo anexo(Long id) {
        return anexos.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Anexo não encontrado."));
    }

    public Anexo alterarTituloAnexo(Long id, String titulo) {
        Anexo a = anexo(id);
        a.alterarTitulo(titulo);
        return a;
    }

    public Anexo desativarAnexo(Long id) {
        Anexo a = anexo(id);
        a.desativar(auditor.getCurrentAuditor().orElse("sistema"), Instant.now(relogio));
        return a;
    }
}
