package br.gov.sp.defensoria.grp.licitacoes.aplicacao;

import br.gov.sp.defensoria.grp.comum.ArquivoRecebido;
import br.gov.sp.defensoria.grp.comum.Liberacao;
import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.Trava;
import br.gov.sp.defensoria.grp.comum.UnidadeGestora;
import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegrasDoSistema;
import br.gov.sp.defensoria.grp.contratos.ContratosParaLicitacoes;
import br.gov.sp.defensoria.grp.licitacoes.aplicacao.DominioPncpService.Tabela;
import br.gov.sp.defensoria.grp.licitacoes.dominio.ArquivoProcesso;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Cotacao;
import br.gov.sp.defensoria.grp.licitacoes.dominio.DocumentoPlanejamento;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.ConclusaoParecer;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.FonteCotacao;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.MetodoCalculo;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.SituacaoItem;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.SituacaoProcesso;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.TipoDocumento;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Fase;
import br.gov.sp.defensoria.grp.licitacoes.dominio.FaseProcesso;
import br.gov.sp.defensoria.grp.licitacoes.dominio.ItemPca;
import br.gov.sp.defensoria.grp.licitacoes.dominio.ItemProcesso;
import br.gov.sp.defensoria.grp.licitacoes.dominio.ProcessoContratacao;
import br.gov.sp.defensoria.grp.licitacoes.dominio.SecaoDocumento;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Textos;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Processo de contratação: itens (do PCA), pesquisa de preços, ETP e TR, dados da fase preparatória,
 * andamento das fases, resultado por item e arquivos.
 */
@Service
@Transactional
public class ProcessosService {

    /** Códigos do PNCP para o amparo legal da dispensa por valor (tabela dominio_pncp). */
    private static final int AMPARO_DISPENSA_OBRAS = 18;
    private static final int AMPARO_DISPENSA_COMPRAS = 19;

    /** Pendência que impede sair da fase preparatória (ou só um aviso, se bloqueia = false). */
    public record Pendencia(String mensagem, String aba, boolean bloqueia) {
    }

    private final ProcessoRepository processos;
    private final ItemProcessoRepository itens;
    private final FaseProcessoRepository fases;
    private final DocumentoPlanejamentoRepository documentos;
    private final ArquivoProcessoRepository arquivos;
    private final PlanejamentoService planejamento;
    private final DominioPncpService dominio;
    private final ContratosParaLicitacoes contratos;
    private final EnviosEmAberto enviosEmAberto;
    private final RegrasDoSistema regras;

    ProcessosService(ProcessoRepository processos, ItemProcessoRepository itens, FaseProcessoRepository fases,
                     DocumentoPlanejamentoRepository documentos, ArquivoProcessoRepository arquivos,
                     PlanejamentoService planejamento, DominioPncpService dominio, ContratosParaLicitacoes contratos,
                     EnviosEmAberto enviosEmAberto, RegrasDoSistema regras) {
        this.regras = regras;
        this.processos = processos;
        this.itens = itens;
        this.fases = fases;
        this.documentos = documentos;
        this.arquivos = arquivos;
        this.planejamento = planejamento;
        this.dominio = dominio;
        this.contratos = contratos;
        this.enviosEmAberto = enviosEmAberto;
    }

    // ---------- Processo ----------

    @Transactional(readOnly = true)
    public List<ProcessoContratacao> processos() {
        return processos.listar();
    }

    @Transactional(readOnly = true)
    public ProcessoContratacao processo(Long id) {
        return processos.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Processo não encontrado."));
    }

    private void validarCodigos(ProcessoContratacao.Dados d, ProcessoContratacao atual) {
        boolean novo = atual == null;
        dominio.exigir(Tabela.MODALIDADE, d.modalidade(), novo ? null : atual.getModalidade());
        dominio.exigir(Tabela.INSTRUMENTO_CONVOCATORIO, d.instrumentoConvocatorio(), novo ? null : atual.getInstrumentoConvocatorio());
        dominio.exigir(Tabela.MODO_DISPUTA, d.modoDisputa(), novo ? null : atual.getModoDisputa());
        dominio.exigir(Tabela.CRITERIO_JULGAMENTO, d.criterioJulgamento(), novo ? null : atual.getCriterioJulgamento());
        dominio.exigir(Tabela.AMPARO_LEGAL, d.amparoLegal(), novo ? null : atual.getAmparoLegal());
    }

    public ProcessoContratacao criar(ProcessoContratacao.Dados d) {
        UnidadeGestora ug = planejamento.unidade(d.unidadeGestoraId(), null);
        int ano = LocalDate.now().getYear();
        ProcessoContratacao p = new ProcessoContratacao(ug, ano, processos.ultimoNumero(ug.getId(), (short) ano) + 1);
        validarCodigos(d, null);
        p.alterar(d);
        processos.save(p);
        fases.save(new FaseProcesso(p.getId(), Fase.PREPARATORIA, LocalDate.now(), null));
        return p;
    }

    public ProcessoContratacao alterar(Long id, ProcessoContratacao.Dados d) {
        ProcessoContratacao p = processo(id);
        if (d.unidadeGestoraId() != null && !d.unidadeGestoraId().equals(p.getUnidadeGestora().getId())) {
            throw new RegraNegocioException("A Unidade Gestora do processo não muda.");
        }
        validarCodigos(d, p);
        p.alterar(d);
        return p;
    }

    public void excluir(Long id) {
        ProcessoContratacao p = processo(id);
        if (p.getFase() != Fase.PREPARATORIA || p.publicado()) {
            if (p.publicado() && Liberacao.administradorGeral()) {
                throw new RegraNegocioException("A contratação está publicada no PNCP. Exclua primeiro a publicação, na aba PNCP; "
                        + "depois o processo pode ser excluído.");
            }
            Liberacao.exigir(Trava.EXCLUSAO_LICITACAO, Trava.EXCLUSAO_LICITACAO.area(),
                    "Só um processo na fase preparatória, ainda não publicado, pode ser excluído. Depois disso, revogue ou anule.",
                    "O processo " + p.numeroAno() + " já saiu da fase preparatória. Ele será apagado com itens, preços, ETP, TR, "
                            + "resultado, fases e arquivos, e só a Auditoria guarda o registro. Não dá para desfazer.");
        }
        enviosEmAberto.exigirNenhumDoProcesso(id);
        processos.delete(p);
    }

    public ProcessoContratacao alterarPreparatoria(Long id, ProcessoContratacao.DadosPreparatoria d) {
        ProcessoContratacao p = processo(id);
        p.alterarPreparatoria(d, LocalDate.now());
        return p;
    }

    // ---------- Itens ----------

    @Transactional(readOnly = true)
    public List<ItemProcesso> itens(Long processoId) {
        return itens.findAllByProcessoIdOrderByNumeroItem(processoId);
    }

    @Transactional(readOnly = true)
    public ItemProcesso item(Long processoId, Long itemId) {
        ItemProcesso i = itens.findById(itemId).orElseThrow(() -> new RecursoNaoEncontradoException("Item não encontrado."));
        if (!i.getProcesso().getId().equals(processoId)) {
            throw new RecursoNaoEncontradoException("Item não encontrado.");
        }
        return i;
    }

    /** Traz itens do PCA para o processo (mesma UG; o item não pode estar em outro processo em andamento). */
    public List<ItemProcesso> incluirDoPca(Long processoId, List<Long> itensPca) {
        ProcessoContratacao p = processo(processoId);
        p.exigirPreparatoria();
        if (itensPca == null || itensPca.isEmpty()) {
            throw new RegraNegocioException("Escolha os itens do PCA.");
        }
        int numero = itens.ultimoNumero(processoId);
        List<ItemProcesso> novos = new ArrayList<>();
        List<ItemProcesso> emUso = itens.doPca(itensPca);
        for (Long id : itensPca) {
            ItemPca ip = planejamento.itemPca(id);
            if (!ip.getPca().getUnidadeGestora().getId().equals(p.getUnidadeGestora().getId())) {
                throw new RegraNegocioException("O item " + ip.getNumeroItem() + " é do PCA de outra Unidade Gestora.");
            }
            if (ip.isExcluido()) {
                throw new RegraNegocioException("O item " + ip.getNumeroItem() + " foi excluído do PCA.");
            }
            emUso.stream().filter(u -> u.getItemPca().getId().equals(id)
                            && (u.getProcesso().getId().equals(processoId) || !u.getProcesso().getSituacao().encerrada()
                            || u.getSituacao() == SituacaoItem.HOMOLOGADO))
                    .findFirst().ifPresent(u -> {
                        throw new RegraNegocioException("O item " + ip.getNumeroItem() + " do PCA já está no processo "
                                + u.getProcesso().numeroAno() + ".");
                    });
            ItemProcesso i = new ItemProcesso(p, ++numero, ip);
            String codigo = ip.getCodigoItem() != null && ip.getCodigoItem().length() <= 20 ? ip.getCodigoItem() : null;
            String unidade = ip.getUnidadeFornecimento().length() > 30 ? ip.getUnidadeFornecimento().substring(0, 30)
                    : ip.getUnidadeFornecimento();
            i.alterar(new ItemProcesso.Dados(id, ip.getTipo(), codigo, ip.titulo(), unidade,
                    ip.getQuantidade().signum() > 0 ? ip.getQuantidade() : BigDecimal.ONE, null, null, false));
            novos.add(itens.save(i));
        }
        return novos;
    }

    public ItemProcesso salvarItem(Long processoId, Long itemId, ItemProcesso.Dados d) {
        ProcessoContratacao p = processo(processoId);
        p.exigirPreparatoria();
        ItemProcesso i = itemId == null ? new ItemProcesso(p, itens.ultimoNumero(processoId) + 1, null) : item(processoId, itemId);
        dominio.exigir(Tabela.CRITERIO_JULGAMENTO, d.criterioJulgamento(), itemId == null ? null : i.getCriterioJulgamento());
        dominio.exigir(Tabela.TIPO_BENEFICIO, d.tipoBeneficio(), itemId == null ? null : i.getTipoBeneficio());
        i.alterar(d);
        return itens.save(i);
    }

    public void excluirItem(Long processoId, Long itemId) {
        processo(processoId).exigirPreparatoria();
        ItemProcesso i = item(processoId, itemId);
        if (i.isPncpEnviado()) {
            throw new RegraNegocioException("O item " + i.getNumeroItem() + " está publicado, e o PNCP não exclui item de "
                    + "contratação. Registre o resultado dele como cancelado, ou exclua antes a publicação na aba PNCP.");
        }
        itens.delete(i);
    }

    // ---------- Pesquisa de preços ----------

    public ItemProcesso incluirCotacao(Long processoId, Long itemId, Cotacao.Dados d) {
        processo(processoId).exigirPreparatoria();
        ItemProcesso i = item(processoId, itemId);
        i.incluirCotacao(d, LocalDate.now());
        return itens.saveAndFlush(i);
    }

    /** Vários preços de uma vez; o que já está na pesquisa do item (mesma referência) não entra de novo. */
    public ItemProcesso incluirCotacoes(Long processoId, Long itemId, List<Cotacao.Dados> escolhidos) {
        processo(processoId).exigirPreparatoria();
        if (escolhidos == null || escolhidos.isEmpty()) {
            throw new RegraNegocioException("Escolha ao menos um preço.");
        }
        ItemProcesso i = item(processoId, itemId);
        for (Cotacao.Dados d : escolhidos) {
            if (d.referencia() != null && i.getCotacoes().stream().anyMatch(c -> d.referencia().strip().equals(c.getReferencia()))) {
                throw new RegraNegocioException("Este preço já está na pesquisa do item: " + d.referencia());
            }
            i.incluirCotacao(d, LocalDate.now());
        }
        return itens.saveAndFlush(i);
    }

    public ItemProcesso alterarCotacao(Long processoId, Long itemId, Long cotacaoId, Cotacao.Dados d) {
        processo(processoId).exigirPreparatoria();
        ItemProcesso i = item(processoId, itemId);
        i.alterarCotacao(cotacaoId, d, LocalDate.now());
        return i;
    }

    public ItemProcesso excluirCotacao(Long processoId, Long itemId, Long cotacaoId) {
        processo(processoId).exigirPreparatoria();
        ItemProcesso i = item(processoId, itemId);
        i.excluirCotacao(cotacaoId);
        return i;
    }

    public ItemProcesso definirCalculo(Long processoId, Long itemId, MetodoCalculo metodo, String justificativa) {
        processo(processoId).exigirPreparatoria();
        ItemProcesso i = item(processoId, itemId);
        i.definirCalculo(metodo, justificativa);
        return i;
    }

    // ---------- ETP e TR ----------

    public DocumentoPlanejamento documento(Long processoId, TipoDocumento tipo) {
        processo(processoId);
        return documentos.findByProcessoIdAndTipo(processoId, tipo)
                .orElseGet(() -> documentos.save(new DocumentoPlanejamento(processoId, tipo)));
    }

    public DocumentoPlanejamento salvarDocumento(Long processoId, TipoDocumento tipo, String responsavel,
                                                 Map<SecaoDocumento, String> secoes) {
        processo(processoId).exigirPreparatoria();
        DocumentoPlanejamento d = documento(processoId, tipo);
        d.alterar(responsavel, secoes);
        return d;
    }

    public DocumentoPlanejamento concluirDocumento(Long processoId, TipoDocumento tipo) {
        processo(processoId).exigirPreparatoria();
        DocumentoPlanejamento d = documento(processoId, tipo);
        d.concluir(planejamento.login(), regrasDoDocumento(d));
        return d;
    }

    /** As regras do dia em que o documento foi concluído (ou de hoje, enquanto não foi). */
    @Transactional(readOnly = true)
    public Function<RegraSistema, String> regrasDoDocumento(DocumentoPlanejamento d) {
        LocalDate data = d.getConcluidoEm() == null ? LocalDate.now()
                : LocalDate.ofInstant(d.getConcluidoEm(), ZoneId.systemDefault());
        return r -> regras.valor(r, data);
    }

    public DocumentoPlanejamento dispensarDocumento(Long processoId, TipoDocumento tipo, String justificativa) {
        processo(processoId).exigirPreparatoria();
        DocumentoPlanejamento d = documento(processoId, tipo);
        d.dispensar(justificativa, planejamento.login());
        return d;
    }

    public DocumentoPlanejamento reabrirDocumento(Long processoId, TipoDocumento tipo) {
        processo(processoId).exigirPreparatoria();
        DocumentoPlanejamento d = documento(processoId, tipo);
        d.reabrir();
        return d;
    }

    // ---------- Fases ----------

    @Transactional(readOnly = true)
    public List<FaseProcesso> historico(Long processoId) {
        return fases.findAllByProcessoIdOrderByInicioAscIdAsc(processoId);
    }

    /**
     * O que vale para a pesquisa de preços do processo na data de referência.
     *
     * @param referencia hoje, na fase preparatória; depois, o dia em que ela terminou, para o passado não mudar
     */
    public record LimitesPesquisa(LocalDate referencia, int minimoPrecos, Map<FonteCotacao, Integer> validadeEmMeses,
                                  BigDecimal foraDaMedia) {
        public boolean antiga(Cotacao c) {
            return c.antiga(referencia, validadeEmMeses.get(c.getFonte()));
        }

        /** Se o preço passa, para mais ou para menos, do percentual da mediana que a regra aceita. */
        public boolean destoa(BigDecimal preco, BigDecimal mediana) {
            return preco.subtract(mediana).abs().compareTo(mediana.multiply(foraDaMedia).movePointLeft(2)) > 0;
        }
    }

    @Transactional(readOnly = true)
    public LimitesPesquisa limitesPesquisa(ProcessoContratacao p) {
        LocalDate referencia = p.getFase() == Fase.PREPARATORIA ? LocalDate.now()
                : historico(p.getId()).stream().filter(f -> f.getFase() == Fase.PREPARATORIA).map(FaseProcesso::getFim)
                        .filter(Objects::nonNull).max(LocalDate::compareTo).orElse(LocalDate.now());
        Map<FonteCotacao, Integer> validade = new EnumMap<>(FonteCotacao.class);
        for (FonteCotacao f : FonteCotacao.values()) {
            validade.put(f, regras.inteiro(f.regraDeValidade(), referencia));
        }
        return new LimitesPesquisa(referencia, regras.inteiro(RegraSistema.LICITACAO_MINIMO_PRECOS, referencia), validade,
                regras.numero(RegraSistema.LICITACAO_PRECO_FORA_DA_MEDIA, referencia));
    }

    /** Dispensa por valor (art. 75, I e II) com estimativa acima do limite do ano: só aviso. */
    private Optional<String> avisoDispensaPorValor(ProcessoContratacao p, List<ItemProcesso> its) {
        RegraSistema regra = switch (p.getAmparoLegal()) {
            case AMPARO_DISPENSA_OBRAS -> RegraSistema.LICITACAO_DISPENSA_OBRAS;
            case AMPARO_DISPENSA_COMPRAS -> RegraSistema.LICITACAO_DISPENSA_COMPRAS;
            default -> null;
        };
        if (regra == null) {
            return Optional.empty();
        }
        BigDecimal estimado = its.stream().map(ItemProcesso::valorTotalEstimado).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal limite = regras.numero(regra, LocalDate.now());
        return estimado.compareTo(limite) <= 0 ? Optional.empty()
                : Optional.of("O valor estimado (" + moeda(estimado) + ") passa do limite da dispensa por valor ("
                        + moeda(limite) + ", art. 75, " + (regra == RegraSistema.LICITACAO_DISPENSA_OBRAS ? "I" : "II")
                        + "). Confira o amparo legal.");
    }

    private static String moeda(BigDecimal v) {
        return NumberFormat.getCurrencyInstance(Locale.of("pt", "BR")).format(v).replace('\u00a0', ' ');
    }

    /** O que falta para sair da fase preparatória (art. 18 e art. 72 da Lei 14.133/2021). */
    @Transactional(readOnly = true)
    public List<Pendencia> pendencias(Long processoId) {
        ProcessoContratacao p = processo(processoId);
        List<Pendencia> lista = new ArrayList<>();
        if (p.getFase() != Fase.PREPARATORIA) {
            return lista;
        }
        List<ItemProcesso> its = itens(processoId);
        if (its.isEmpty()) {
            lista.add(new Pendencia("Inclua os itens (do PCA ou fora dele).", "itens", true));
        }
        if (its.stream().anyMatch(i -> i.getItemPca() == null) && p.getJustificativaForaPca() == null) {
            lista.add(new Pendencia("Há itens fora do PCA: justifique a contratação não prevista no plano.", "dados", true));
        }
        LimitesPesquisa limites = limitesPesquisa(p);
        its.stream().map(i -> i.pendenciaPesquisa(limites.minimoPrecos())).filter(Objects::nonNull)
                .forEach(m -> lista.add(new Pendencia(m, "pesquisa", true)));
        its.forEach(i -> i.getCotacoes().stream().filter(c -> !c.isDescartada() && limites.antiga(c)).findFirst()
                .ifPresent(c -> lista.add(new Pendencia("Item " + i.getNumeroItem() + ": há preço antigo para a fonte ("
                        + c.getOrigem() + "); confira se ainda vale.", "pesquisa", false))));
        avisoDispensaPorValor(p, its).ifPresent(m -> lista.add(new Pendencia(m, "itens", false)));
        if (documentos.findByProcessoIdAndTipo(processoId, TipoDocumento.ETP).filter(DocumentoPlanejamento::pronto).isEmpty()) {
            exigencia(p, "ETP", "Conclua o Estudo Técnico Preliminar (ou dispense, com justificativa).", "etp").ifPresent(lista::add);
        }
        if (documentos.findByProcessoIdAndTipo(processoId, TipoDocumento.TR).filter(DocumentoPlanejamento::pronto).isEmpty()) {
            exigencia(p, "TR", "Conclua o Termo de Referência.", "tr").ifPresent(lista::add);
        }
        if (p.getParecerJuridicoConclusao() == null) {
            exigencia(p, "PARECER", "Registre o parecer jurídico (art. 53).", "preparatoria").ifPresent(lista::add);
        } else if (p.getParecerJuridicoConclusao() == ConclusaoParecer.DESFAVORAVEL) {
            lista.add(new Pendencia("O parecer jurídico foi desfavorável: a autoridade deve motivar a continuidade.",
                    "preparatoria", false));
        }
        if (p.getDisponibilidadeOrcamentaria() == null) {
            exigencia(p, "DOTACAO", "Informe a disponibilidade orçamentária (dotação, reserva ou pré-empenho).",
                    "preparatoria").ifPresent(lista::add);
        }
        if (p.getAutorizacaoData() == null || p.getAutorizacaoAutoridade() == null) {
            exigencia(p, "AUTORIZACAO", "Registre a autorização da autoridade competente.", "preparatoria").ifPresent(lista::add);
        }
        if (p.getInstrumentoConvocatorio() != 3) {
            if (p.getNumeroCompra() == null) {
                lista.add(new Pendencia("Informe o número do " + (p.getInstrumentoConvocatorio() == 1 ? "edital" : "aviso") + ".", "dados", true));
            }
            if (p.getDataAberturaProposta() == null || p.getDataEncerramentoProposta() == null) {
                lista.add(new Pendencia("Informe a abertura e o encerramento do recebimento de propostas.", "dados", true));
            }
        }
        return lista;
    }

    /** O que falta, conforme a regra de hoje para a forma da contratação: bloqueia, só avisa ou não se aplica. */
    private Optional<Pendencia> exigencia(ProcessoContratacao p, String qual, String mensagem, String aba) {
        String regra = regras.valor(RegraSistema.valueOf("LICITACAO_EXIGE_" + qual + "_" + p.getForma().name()), LocalDate.now());
        return RegraSistema.NAO_SE_APLICA.equals(regra) ? Optional.empty()
                : Optional.of(new Pendencia(mensagem, aba, !RegraSistema.AVISO.equals(regra)));
    }

    public ProcessoContratacao avancar(Long processoId, Fase nova, LocalDate data, String observacao) {
        ProcessoContratacao p = processo(processoId);
        LocalDate quando = Textos.exigir(data, "A data de início da fase");
        if (quando.isAfter(LocalDate.now())) {
            throw new RegraNegocioException("A data de início da fase não pode ser futura.");
        }
        if (p.getFase() == Fase.PREPARATORIA) {
            List<String> bloqueios = pendencias(processoId).stream().filter(Pendencia::bloqueia).map(Pendencia::mensagem).toList();
            if (!bloqueios.isEmpty()) {
                throw new RegraNegocioException("Antes de sair da fase preparatória: " + String.join(" ", bloqueios));
            }
        }
        List<Fase> proximas = p.proximasFases();
        if (!proximas.isEmpty() && nova != proximas.getFirst() && proximas.contains(nova)
                && (observacao == null || observacao.isBlank())) {
            throw new RegraNegocioException("Para pular a fase “" + proximas.getFirst().nome(p.getForma())
                    + "”, explique na observação.");
        }
        p.avancar(nova);
        trocarFase(p, nova, quando, observacao);
        return p;
    }

    public ProcessoContratacao voltar(Long processoId, Fase anterior, String motivo) {
        ProcessoContratacao p = processo(processoId);
        Textos.obrigatorio(motivo, 2000, "O motivo de voltar a fase");
        if (anterior == Fase.PREPARATORIA) {
            enviosEmAberto.exigirNenhumDoProcesso(processoId);
        }
        p.voltar(anterior);
        trocarFase(p, anterior, LocalDate.now(), motivo);
        return p;
    }

    private void trocarFase(ProcessoContratacao p, Fase nova, LocalDate data, String observacao) {
        List<FaseProcesso> h = historico(p.getId());
        h.stream().filter(f -> f.getFim() == null).forEach(f -> {
            if (data.isBefore(f.getInicio())) {
                throw new RegraNegocioException("A data não pode ser anterior ao início da fase atual ("
                        + f.getInicio().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")) + ").");
            }
            f.encerrar(data);
        });
        FaseProcesso f = new FaseProcesso(p.getId(), nova, data, observacao);
        if (nova == Fase.ENCERRADA) {
            f.encerrar(data);
        }
        fases.save(f);
    }

    public ProcessoContratacao suspender(Long processoId, String motivo) {
        ProcessoContratacao p = processo(processoId);
        p.suspender(motivo);
        return p;
    }

    public ProcessoContratacao retomar(Long processoId) {
        ProcessoContratacao p = processo(processoId);
        p.retomar();
        return p;
    }

    /** Encerra o processo e acerta a situação dos itens que ainda estavam em andamento. */
    public ProcessoContratacao encerrar(Long processoId, SituacaoProcesso nova, String motivo, LocalDate data) {
        ProcessoContratacao p = processo(processoId);
        List<ItemProcesso> its = itens(processoId);
        if (nova == SituacaoProcesso.HOMOLOGADA) {
            List<String> abertos = its.stream().filter(i -> i.getSituacao() == SituacaoItem.EM_ANDAMENTO)
                    .map(i -> String.valueOf(i.getNumeroItem())).toList();
            if (!abertos.isEmpty()) {
                throw new RegraNegocioException("Registre o resultado dos itens " + String.join(", ", abertos) + " antes de homologar.");
            }
            if (its.stream().noneMatch(i -> i.getSituacao() == SituacaoItem.HOMOLOGADO)) {
                throw new RegraNegocioException("Nenhum item foi homologado: o processo é deserto ou fracassado.");
            }
        }
        p.encerrar(nova, motivo, data, LocalDate.now());
        SituacaoItem dosAbertos = switch (nova) {
            case DESERTA -> SituacaoItem.DESERTO;
            case FRACASSADA -> SituacaoItem.FRACASSADO;
            default -> SituacaoItem.CANCELADO;
        };
        its.stream().filter(i -> i.getSituacao() == SituacaoItem.EM_ANDAMENTO).forEach(i -> i.registrarResultado(
                new ItemProcesso.DadosResultado(dosAbertos, null, null, null, null, data), LocalDate.now()));
        trocarFase(p, Fase.ENCERRADA, data, motivo);
        return p;
    }

    public ItemProcesso registrarResultado(Long processoId, Long itemId, ItemProcesso.DadosResultado d) {
        ProcessoContratacao p = processo(processoId);
        p.exigirAlteravel();
        if (p.getFase() == Fase.PREPARATORIA || p.getFase() == Fase.DIVULGACAO) {
            throw new RegraNegocioException("O resultado dos itens é registrado depois das propostas.");
        }
        if (d.fornecedorId() != null && contratos.fornecedores(List.of(d.fornecedorId())).isEmpty()) {
            throw new RegraNegocioException("Fornecedor não encontrado.");
        }
        ItemProcesso i = item(processoId, itemId);
        i.registrarResultado(d, LocalDate.now());
        return i;
    }

    // ---------- Arquivos ----------

    @Transactional(readOnly = true)
    public List<ArquivoProcesso> arquivos(Long processoId) {
        return arquivos.findAllByProcessoIdOrderById(processoId);
    }

    @Transactional(readOnly = true)
    public ArquivoProcesso arquivo(Long processoId, Long arquivoId) {
        ArquivoProcesso a = arquivos.findById(arquivoId).orElseThrow(() -> new RecursoNaoEncontradoException("Arquivo não encontrado."));
        if (!a.getProcessoId().equals(processoId)) {
            throw new RecursoNaoEncontradoException("Arquivo não encontrado.");
        }
        return a;
    }

    public ArquivoProcesso incluirArquivo(Long processoId, Integer tipoDocumento, String titulo, String nome,
                                          byte[] conteudo) {
        processo(processoId);
        dominio.exigir(Tabela.TIPO_DOCUMENTO, tipoDocumento, null);
        regras.conferirTamanho(RegraSistema.ARQUIVO_LICITACOES, conteudo);
        ArquivoRecebido a = ArquivoRecebido.conferir(nome, conteudo);
        return arquivos.save(new ArquivoProcesso(processoId, tipoDocumento, titulo, a.nome(), a.tipoConteudo(), a.conteudo()));
    }

    /** Só depois que o arquivo saiu do PNCP (ou se o GRP não sabe o número dele lá). */
    void apagarArquivo(ArquivoProcesso a) {
        arquivos.delete(a);
    }

    public void excluirArquivo(Long processoId, Long arquivoId) {
        ArquivoProcesso a = arquivo(processoId, arquivoId);
        if (a.enviado()) {
            throw new RegraNegocioException("O arquivo já foi publicado no PNCP e não pode ser excluído aqui.");
        }
        enviosEmAberto.exigirNenhumDoProcesso(processoId);
        arquivos.delete(a);
    }

    @Transactional(readOnly = true)
    public List<ContratosParaLicitacoes.Instrumento> instrumentos(Long processoId) {
        return contratos.instrumentosDoProcesso(processo(processoId).getProcessoAdministrativo());
    }
}
