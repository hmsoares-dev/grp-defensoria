package br.gov.sp.defensoria.grp.licitacoes.aplicacao;

import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.UnidadeGestora;
import br.gov.sp.defensoria.grp.comum.UnidadeGestoraRepository;
import br.gov.sp.defensoria.grp.licitacoes.aplicacao.DominioPncpService.Tabela;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Demanda;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.TipoItem;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.SituacaoDemanda;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.SituacaoItem;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.SituacaoPncpItem;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.SituacaoProcesso;
import br.gov.sp.defensoria.grp.licitacoes.dominio.ItemDemanda;
import br.gov.sp.defensoria.grp.licitacoes.dominio.ItemPca;
import br.gov.sp.defensoria.grp.licitacoes.dominio.ItemProcesso;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Pca;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Textos;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.data.domain.AuditorAware;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Planejamento das contratações: demandas das Unidades (DFD) e o Plano de Contratações Anual. Incluir uma
 * demanda no PCA cria o plano do ano (se ainda não existir) e copia os itens da demanda para ele.
 */
@Service
@Transactional
public class PlanejamentoService {

    public enum Decisao { INCLUIR_NO_PCA, DEVOLVER, REJEITAR }

    /** Como o item do PCA está sendo executado: sem processo, em contratação ou contratado. */
    public enum Execucao { NAO_INICIADO, EM_CONTRATACAO, CONTRATADO, NAO_CONTRATADO }

    public record ExecucaoItem(Execucao execucao, List<String> processos) {
    }

    private final DemandaRepository demandas;
    private final PcaRepository pcas;
    private final ItemPcaRepository itensPca;
    private final ItemProcessoRepository itensProcesso;
    private final UnidadeGestoraRepository unidades;
    private final DominioPncpService dominio;
    private final AuditorAware<String> auditor;
    private final EnviosEmAberto enviosEmAberto;
    private final UnidadePncpRepository unidadesPncp;
    private final CatalogoComprasService catalogo;
    private final CatalogoPdmService pdms;

    PlanejamentoService(DemandaRepository demandas, PcaRepository pcas, ItemPcaRepository itensPca,
                        ItemProcessoRepository itensProcesso, UnidadeGestoraRepository unidades,
                        DominioPncpService dominio, AuditorAware<String> auditor, EnviosEmAberto enviosEmAberto,
                        UnidadePncpRepository unidadesPncp, CatalogoComprasService catalogo,
                        CatalogoPdmService pdms) {
        this.demandas = demandas;
        this.pcas = pcas;
        this.itensPca = itensPca;
        this.itensProcesso = itensProcesso;
        this.unidades = unidades;
        this.dominio = dominio;
        this.auditor = auditor;
        this.enviosEmAberto = enviosEmAberto;
        this.unidadesPncp = unidadesPncp;
        this.catalogo = catalogo;
        this.pdms = pdms;
    }

    String login() {
        return auditor.getCurrentAuditor().orElse("sistema");
    }

    UnidadeGestora unidade(Long id, Long atual) {
        UnidadeGestora u = unidades.findById(Textos.exigir(id, "A Unidade Gestora"))
                .orElseThrow(() -> new RegraNegocioException("Unidade Gestora não encontrada."));
        if (!u.isAtiva() && !u.getId().equals(atual)) {
            throw new RegraNegocioException("A Unidade Gestora " + u.getCodigo() + " está desativada.");
        }
        return u;
    }

    // ---------- Demandas ----------

    @Transactional(readOnly = true)
    public List<Demanda> demandas(Integer ano) {
        return demandas.listar(ano == null ? null : ano.shortValue());
    }

    @Transactional(readOnly = true)
    public Demanda demanda(Long id) {
        return demandas.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Demanda não encontrada."));
    }

    public Demanda salvarDemanda(Long id, Demanda.Dados d, List<ItemDemanda.Dados> itens) {
        Demanda dem;
        if (id == null) {
            UnidadeGestora ug = unidade(d.unidadeGestoraId(), null);
            int ano = Textos.exigir(d.ano(), "O ano do PCA");
            if (ano < 2000 || ano > LocalDate.now().getYear() + 2) {
                throw new RegraNegocioException("Ano do PCA inválido.");
            }
            dem = new Demanda(ug, ano, numeroDoDfd(ug, ano, d.numeroDfd()));
        } else {
            dem = demanda(id);
        }
        dem.alterar(d, LocalDate.now());
        dem.definirItens(completar(itens, dem));
        dem.relacionar(relacionadas(d.relacionadas(), dem));
        return demandas.save(dem);
    }

    /** O número informado (DFD já feito no Compras.gov.br) ou o próximo da UG no ano corrente. */
    private Demanda.Numero numeroDoDfd(UnidadeGestora ug, int anoPca, String informado) {
        Demanda.Numero n = Demanda.Numero.ler(informado);
        if (n == null) {
            int ano = Math.min(LocalDate.now().getYear(), anoPca);
            return new Demanda.Numero(demandas.ultimoNumero(ug.getId(), (short) ano) + 1, ano);
        }
        if (demandas.existsByUnidadeGestoraIdAndAnoDocumentoAndNumero(ug.getId(), (short) n.ano(), n.numero())) {
            throw new RegraNegocioException("Já existe o DFD " + n.numero() + "/" + n.ano() + " na UG " + ug.getCodigo() + ".");
        }
        return n;
    }

    /** Confere a categoria de cada item e completa a classe, o grupo e o PDM quando só veio o nome (ou só o código). */
    private List<ItemDemanda.Dados> completar(List<ItemDemanda.Dados> itens, Demanda atual) {
        if (itens == null || itens.isEmpty()) {
            return List.of();
        }
        List<CatalogoComprasService.Classe> classes = catalogo.classes();
        List<ItemDemanda.Dados> r = new ArrayList<>();
        for (ItemDemanda.Dados i : itens) {
            boolean jaUsada = atual.getItens().stream().anyMatch(x -> Objects.equals(x.getCategoriaPca(), i.categoriaPca()));
            dominio.exigir(Tabela.CATEGORIA_ITEM_PCA, i.categoriaPca(), jaUsada ? i.categoriaPca() : null);
            String codigo = i.classificacaoSuperiorCodigo() == null || i.classificacaoSuperiorCodigo().isBlank()
                    ? CatalogoComprasService.codigoPeloNome(classes, i.tipo(), i.classificacaoSuperiorNome())
                    : i.classificacaoSuperiorCodigo();
            CatalogoPdmService.Pdm pdm = pdm(i.tipo(), i.pdmCodigo(), i.pdmDescricao(), codigo);
            r.add(new ItemDemanda.Dados(i.tipo(), i.categoriaPca(), codigo, i.classificacaoSuperiorNome(),
                    pdm == null ? i.pdmCodigo() : pdm.codigo(), pdm == null ? i.pdmDescricao() : pdm.nome(), i.codigoCatalogo(), i.descricao(), i.unidadeFornecimento(), i.quantidade(),
                    i.valorUnitario()));
        }
        return r;
    }

    /** O PDM do catálogo, quando falta o código ou o nome dele; nulo se não há o que completar ou não se achou um só. */
    private CatalogoPdmService.Pdm pdm(TipoItem tipo, String codigo, String nome, String classe) {
        boolean semCodigo = codigo == null || codigo.isBlank();
        boolean semNome = nome == null || nome.isBlank();
        return tipo == TipoItem.MATERIAL && semCodigo != semNome ? pdms.achar(codigo, nome, classe) : null;
    }

    private Set<Demanda> relacionadas(List<Long> ids, Demanda atual) {
        if (ids == null || ids.isEmpty()) {
            return Set.of();
        }
        Set<Demanda> outras = new LinkedHashSet<>(demandas.findAllById(new LinkedHashSet<>(ids)));
        if (outras.size() != new LinkedHashSet<>(ids).size()
                || outras.stream().anyMatch(o -> !o.getUnidadeGestora().getId().equals(atual.getUnidadeGestora().getId()))) {
            throw new RegraNegocioException("Relacione só com DFDs da mesma Unidade Gestora.");
        }
        return outras;
    }

    public Demanda acompanharDemanda(Long id, String texto) {
        Demanda d = demanda(id);
        d.acompanhar(texto);
        return demandas.saveAndFlush(d);
    }

    /** Código de cada UG no PNCP e no Compras.gov.br (UASG), para as que têm. */
    @Transactional(readOnly = true)
    public Map<Long, String> uasgs() {
        Map<Long, String> m = new HashMap<>();
        unidadesPncp.findAll().forEach(u -> m.put(u.getUnidadeGestoraId(), u.getCodigoUnidade()));
        return m;
    }

    /** Resultado da importação: as demandas criadas ou, se houver erro, só os erros (nada é gravado). */
    public record Importacao(List<Demanda> criadas, List<String> erros) {
    }

    /**
     * Importa demandas da planilha modelo (uma linha por item, agrupadas pelo "Nº da demanda"). Tudo ou nada:
     * qualquer erro devolve a lista de linhas a corrigir sem gravar. Entram como rascunho ou já enviadas.
     */
    public Importacao importarDemandas(Long ugId, Integer ano, byte[] arquivo, boolean enviar) {
        UnidadeGestora ug = unidade(ugId, null);
        int a = Textos.exigir(ano, "O ano do PCA");
        if (a < 2000 || a > LocalDate.now().getYear() + 2) {
            throw new RegraNegocioException("Ano do PCA inválido.");
        }
        PlanilhasPca.Leitura leitura = PlanilhasPca.ler(arquivo, dominio.tabela(Tabela.CATEGORIA_ITEM_PCA));
        if (!leitura.erros().isEmpty()) {
            return new Importacao(List.of(), leitura.erros());
        }
        List<String> erros = new ArrayList<>();
        LocalDate hoje = LocalDate.now();
        Set<Demanda.Numero> numeros = new HashSet<>();
        // Primeiro os que já têm número, para os outros não ocuparem o número deles
        List<PlanilhasPca.DemandaLida> ordenadas = leitura.demandas().stream()
                .sorted(Comparator.comparing(l -> l.numeroDfd() == null)).toList();
        for (PlanilhasPca.DemandaLida l : ordenadas) {
            try {
                Demanda.Numero n = numeroDoDfd(ug, a, l.numeroDfd());
                if (l.numeroDfd() != null && !numeros.add(n)) {
                    throw new RegraNegocioException("o número está repetido na planilha.");
                }
                Demanda teste = new Demanda(ug, a, n);
                teste.alterar(l.dados(ug.getId(), a), hoje);
                teste.definirItens(l.itens());
            } catch (RegraNegocioException e) {
                erros.add("Demanda " + l.chave() + " (linha " + l.linha() + "): " + e.getMessage());
            }
        }
        if (!erros.isEmpty()) {
            return new Importacao(List.of(), erros);
        }
        List<Demanda> criadas = new ArrayList<>();
        for (PlanilhasPca.DemandaLida l : ordenadas) {
            Demanda d = salvarDemanda(null, l.dados(ug.getId(), a), l.itens());
            if (enviar) {
                d.enviar();
            }
            criadas.add(d);
        }
        return new Importacao(criadas, List.of());
    }

    @Transactional(readOnly = true)
    public byte[] modeloDemandas(Integer ano) {
        return PlanilhasPca.modelo(dominio.tabela(Tabela.CATEGORIA_ITEM_PCA).values(),
                ano == null ? LocalDate.now().getYear() + 1 : ano);
    }

    /** Demandas em Excel (aba das demandas e aba dos itens), com os mesmos filtros da tela. */
    @Transactional(readOnly = true)
    public byte[] planilhaDemandas(Integer ano, Long ugId, SituacaoDemanda situacao) {
        List<Demanda> lista = demandas(ano).stream()
                .filter(d -> ugId == null || d.getUnidadeGestora().getId().equals(ugId))
                .filter(d -> situacao == null || d.getSituacao() == situacao).toList();
        String titulo = "Demandas do PCA" + (ano == null ? "" : " " + ano)
                + (situacao == null ? "" : " · " + PlanilhasPca.situacao(situacao)) + " · " + lista.size() + " demanda(s)";
        return PlanilhasPca.demandas(lista, c -> dominio.nome(Tabela.CATEGORIA_ITEM_PCA, c), uasgs(), titulo);
    }

    /** O PCA completo em Excel: resumo, totais por categoria e todos os itens (também os excluídos). */
    @Transactional(readOnly = true)
    public byte[] planilhaPca(Long id) {
        Pca p = pca(id);
        List<ItemPca> itens = itensDoPca(id);
        return PlanilhasPca.pca(p, itens, execucao(itens), c -> dominio.nome(Tabela.CATEGORIA_ITEM_PCA, c),
                c -> dominio.nome(Tabela.CATALOGO, c));
    }

    public void excluirDemanda(Long id) {
        Demanda d = demanda(id);
        if (d.getSituacao() != SituacaoDemanda.RASCUNHO) {
            throw new RegraNegocioException("Só uma demanda em rascunho pode ser excluída.");
        }
        demandas.delete(d);
    }

    public Demanda enviarDemanda(Long id) {
        Demanda d = demanda(id);
        d.enviar();
        return d;
    }

    /** Análise pela área de planejamento: inclui no PCA do ano, devolve para ajustes ou rejeita. */
    public Demanda analisarDemanda(Long id, Decisao decisao, String parecer) {
        Demanda d = demanda(id);
        switch (Textos.exigir(decisao, "A decisão")) {
            case DEVOLVER -> d.devolver(parecer, login());
            case REJEITAR -> d.rejeitar(parecer, login());
            case INCLUIR_NO_PCA -> {
                d.incluirNoPca(parecer, login());
                Pca pca = pcas.findByUnidadeGestoraIdAndAno(d.getUnidadeGestora().getId(), (short) d.getAno())
                        .orElseGet(() -> pcas.save(new Pca(d.getUnidadeGestora(), d.getAno())));
                pca.exigirEmElaboracao();
                int numero = itensPca.ultimoNumero(pca.getId());
                // Contratação futura: o PNCP não recebe o DFD, só os itens. Assim o portal mostra de que DFD cada um veio.
                String contratacao = uasgs().getOrDefault(d.getUnidadeGestora().getId(), d.getUnidadeGestora().getCodigo())
                        + "-" + d.numeroAno();
                String nomeContratacao = d.getObjeto().length() > 255 ? d.getObjeto().substring(0, 255) : d.getObjeto();
                for (ItemDemanda i : d.getItens()) {
                    ItemPca item = new ItemPca(pca, ++numero, d);
                    item.alterar(new ItemPca.Dados(i.getCategoriaPca(), 1, i.getTipo(),
                            i.getClassificacaoSuperiorCodigo(), i.getClassificacaoSuperiorNome(), i.getPdmCodigo(),
                            i.getPdmDescricao(), i.getCodigoCatalogo(),
                            i.getDescricao(), i.getUnidadeFornecimento(), i.getQuantidade(), i.getValorUnitario(), null,
                            d.getDataDesejada(), d.getUnidadeRequisitante(), contratacao, nomeContratacao, null));
                    itensPca.save(item);
                }
            }
        }
        return d;
    }

    // ---------- PCA ----------

    @Transactional(readOnly = true)
    public List<Pca> pcas() {
        return pcas.listar();
    }

    @Transactional(readOnly = true)
    public Pca pca(Long id) {
        return pcas.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("PCA não encontrado."));
    }

    public Pca criarPca(Long ugId, Integer ano) {
        UnidadeGestora ug = unidade(ugId, null);
        int a = Textos.exigir(ano, "O ano");
        pcas.findByUnidadeGestoraIdAndAno(ug.getId(), (short) a).ifPresent(p -> {
            throw new RegraNegocioException("Já existe o PCA " + a + " da UG " + ug.getCodigo() + ".");
        });
        return pcas.save(new Pca(ug, a));
    }

    public Pca alterarPca(Long id, String observacao) {
        Pca p = pca(id);
        p.alterarObservacao(observacao);
        return p;
    }

    @Transactional(readOnly = true)
    public List<ItemPca> itensDoPca(Long pcaId) {
        return itensPca.findAllByPcaIdOrderByNumeroItem(pcaId);
    }

    @Transactional(readOnly = true)
    public ItemPca itemPca(Long pcaId, Long itemId) {
        ItemPca i = itensPca.findById(itemId).orElseThrow(() -> new RecursoNaoEncontradoException("Item do PCA não encontrado."));
        if (!i.getPca().getId().equals(pcaId)) {
            throw new RecursoNaoEncontradoException("Item do PCA não encontrado.");
        }
        return i;
    }

    @Transactional(readOnly = true)
    public ItemPca itemPca(Long itemId) {
        return itensPca.findById(itemId).orElseThrow(() -> new RecursoNaoEncontradoException("Item do PCA não encontrado."));
    }

    public ItemPca salvarItemPca(Long pcaId, Long itemId, ItemPca.Dados d) {
        Pca pca = pca(pcaId);
        pca.exigirEmElaboracao();
        ItemPca i = itemId == null ? new ItemPca(pca, itensPca.ultimoNumero(pcaId) + 1, null) : itemPca(pcaId, itemId);
        dominio.exigir(Tabela.CATEGORIA_ITEM_PCA, d.categoriaPca(), itemId == null ? null : i.getCategoriaPca());
        dominio.exigir(Tabela.CATALOGO, d.catalogo(), itemId == null ? null : i.getCatalogo());
        String codigo = Textos.opcional(d.classificacaoSuperiorCodigo(), 100, "O código da classe (material) ou grupo (serviço)");
        if (codigo == null) {
            codigo = CatalogoComprasService.codigoPeloNome(catalogo.classes(), d.tipo(), d.classificacaoSuperiorNome());
        }
        CatalogoPdmService.Pdm pdm = pdm(d.tipo(), d.pdmCodigo(), d.pdmDescricao(), codigo);
        ItemPca.Dados dados = d.comClasse(codigo);
        i.alterar(pdm == null ? dados : dados.comPdm(pdm.codigo(), pdm.nome()));
        return itensPca.save(i);
    }

    /** Item nunca publicado é apagado; publicado, fica marcado como excluído (com justificativa) para ir ao PNCP. */
    public void excluirItemPca(Long pcaId, Long itemId, String justificativa) {
        ItemPca i = itemPca(pcaId, itemId);
        i.getPca().exigirEmElaboracao();
        if (itensProcesso.existsByItemPcaId(itemId)) {
            throw new RegraNegocioException("O item " + i.getNumeroItem() + " já está em um processo de contratação.");
        }
        if (i.getPncpSituacao() == SituacaoPncpItem.NAO_ENVIADO) {
            itensPca.delete(i);
        } else {
            i.excluir(justificativa);
        }
    }

    /** Registra a aprovação da autoridade competente. Só passa o plano que o PNCP pode receber, item por item. */
    public Pca aprovarPca(Long id, LocalDate data, String ato, String autoridade) {
        Pca p = pca(id);
        List<ItemPca> itens = itensPca.findAllByPcaIdOrderByNumeroItem(id);
        if (itens.stream().allMatch(ItemPca::isExcluido)) {
            throw new RegraNegocioException("O PCA não tem itens.");
        }
        exigirCompleto(itens);
        p.aprovar(data, ato, autoridade, login(), LocalDate.now());
        renumerar(itens);
        return p;
    }

    /** O que falta nos itens para o PNCP aceitar o plano. */
    static List<String> pendencias(List<ItemPca> itens) {
        return itens.stream().filter(i -> !i.pendencias().isEmpty())
                .map(i -> "Item " + i.getNumeroItem() + ": " + String.join(" e ", i.pendencias()) + ".").toList();
    }

    static void exigirCompleto(List<ItemPca> itens) {
        List<String> faltas = pendencias(itens);
        if (!faltas.isEmpty()) {
            throw new RegraNegocioException("O PNCP não aceita o PCA assim. Complete: "
                    + String.join(" ", faltas.subList(0, Math.min(5, faltas.size())))
                    + (faltas.size() > 5 ? " E mais " + (faltas.size() - 5) + " item(ns)." : ""));
        }
    }

    /** Tudo o que falta para publicar, nos itens e no cadastro da UG no PNCP. */
    @Transactional(readOnly = true)
    public List<String> pendenciasParaPncp(Pca p, List<ItemPca> itens) {
        List<String> r = new ArrayList<>(pendencias(itens));
        if (unidadesPncp.findByUnidadeGestoraId(p.getUnidadeGestora().getId()).filter(u -> u.getCnpjOrgao() != null).isEmpty()) {
            r.add("Falta o CNPJ do órgão ou o código da unidade (UASG) da UG " + p.getUnidadeGestora().getCodigo()
                    + " em Integração com o PNCP.");
        }
        return r;
    }

    /** O PNCP pede numeração sequencial: fecha os buracos deixados por itens apagados antes de serem publicados. */
    private void renumerar(List<ItemPca> itens) {
        int ultimo = itens.stream().filter(i -> i.getPncpSituacao() != SituacaoPncpItem.NAO_ENVIADO)
                .mapToInt(ItemPca::getNumeroItem).max().orElse(0);
        for (ItemPca i : itens) {
            if (i.getPncpSituacao() == SituacaoPncpItem.NAO_ENVIADO && i.getNumeroItem() != ++ultimo) {
                i.renumerar(ultimo);
                itensPca.saveAndFlush(i);
            }
        }
    }

    public Pca reabrirPca(Long id) {
        Pca p = pca(id);
        enviosEmAberto.exigirNenhumDoPca(id);
        p.reabrir();
        return p;
    }

    public Pca reabrirPcaPublicado(Long id, String motivo) {
        Pca p = pca(id);
        p.reabrirPublicado(motivo, login());
        return p;
    }

    /** Situação de execução de cada item do PCA, pelos processos que o usam. */
    @Transactional(readOnly = true)
    public Map<Long, ExecucaoItem> execucao(List<ItemPca> itens) {
        Map<Long, ExecucaoItem> m = new HashMap<>();
        if (itens.isEmpty()) {
            return m;
        }
        Map<Long, List<ItemProcesso>> porItem = new HashMap<>();
        for (ItemProcesso ip : itensProcesso.doPca(itens.stream().map(ItemPca::getId).toList())) {
            porItem.computeIfAbsent(ip.getItemPca().getId(), k -> new ArrayList<>()).add(ip);
        }
        for (ItemPca i : itens) {
            List<ItemProcesso> lista = porItem.getOrDefault(i.getId(), List.of());
            Execucao e;
            if (lista.isEmpty()) {
                e = Execucao.NAO_INICIADO;
            } else if (lista.stream().anyMatch(ip -> ip.getSituacao() == SituacaoItem.HOMOLOGADO)) {
                e = Execucao.CONTRATADO;
            } else if (lista.stream().anyMatch(ip -> !ip.getProcesso().getSituacao().encerrada())) {
                e = Execucao.EM_CONTRATACAO;
            } else {
                e = lista.stream().allMatch(ip -> ip.getProcesso().getSituacao() == SituacaoProcesso.REVOGADA
                        || ip.getProcesso().getSituacao() == SituacaoProcesso.ANULADA) ? Execucao.NAO_INICIADO : Execucao.NAO_CONTRATADO;
            }
            m.put(i.getId(), new ExecucaoItem(e, lista.stream()
                    .map(ip -> ip.getProcesso().numeroAno()).distinct().toList()));
        }
        return m;
    }

}
