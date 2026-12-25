package br.gov.sp.defensoria.grp.licitacoes.aplicacao;

import br.gov.sp.defensoria.grp.comum.EdicaoSimultanea;
import br.gov.sp.defensoria.grp.comum.Liberacao;
import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.Trava;
import br.gov.sp.defensoria.grp.comum.acesso.Area;
import br.gov.sp.defensoria.grp.contratos.ContratosParaLicitacoes;
import br.gov.sp.defensoria.grp.contratos.ContratosParaObras.Pessoa;
import br.gov.sp.defensoria.grp.licitacoes.aplicacao.DominioPncpService.Codigo;
import br.gov.sp.defensoria.grp.licitacoes.aplicacao.DominioPncpService.Tabela;
import br.gov.sp.defensoria.grp.licitacoes.dominio.ArquivoProcesso;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.SituacaoItem;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.SituacaoPca;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.SituacaoPncpItem;
import br.gov.sp.defensoria.grp.licitacoes.dominio.EnvioPncp;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Fase;
import br.gov.sp.defensoria.grp.licitacoes.dominio.ItemPca;
import br.gov.sp.defensoria.grp.licitacoes.dominio.ItemProcesso;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Pca;
import br.gov.sp.defensoria.grp.licitacoes.dominio.ProcessoContratacao;
import br.gov.sp.defensoria.grp.licitacoes.dominio.SituacaoEnvio;
import br.gov.sp.defensoria.grp.licitacoes.dominio.UnidadePncp;
import br.gov.sp.defensoria.grp.licitacoes.pncp.ClientePncp;
import br.gov.sp.defensoria.grp.licitacoes.pncp.ClientePncp.FalhaDeComunicacao;
import br.gov.sp.defensoria.grp.licitacoes.pncp.ClientePncp.Parte;
import br.gov.sp.defensoria.grp.licitacoes.pncp.ClientePncp.Resposta;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Publicação e sincronização com o PNCP (Manual de Integração v2.6): PCA (seção 9), contratação com
 * documentos (11.1 e 11.6), retificação e situação (11.3), situação dos itens (11.12) e resultados (11.15).
 * <p>
 * O envio nunca acontece dentro de uma transação do banco. Cada chamada tem três passos: gravar o que vai
 * sair (ENVIANDO), chamar o portal sem prender conexão do banco, e gravar a resposta junto com a marca de
 * enviado. Assim, uma falha no meio não apaga o que o PNCP já aceitou, e o próximo envio continua de onde
 * parou. Sem resposta certa, a chamada fica INCERTO e só é repetida depois que alguém confere no portal.
 */
@Service
public class PncpService {

    /** Uma chamada que será (ou foi) feita ao PNCP. */
    public record Operacao(String descricao, String metodo, String endereco, String conteudo, Integer status,
                           String resposta, Boolean sucesso) {
    }

    public record Resultado(boolean sucesso, String mensagem, List<Operacao> operacoes) {
    }

    public record Status(String ambiente, String enderecoBase, boolean configurado) {
    }

    private static final Pattern SEQ_PCA = Pattern.compile("/pca/(\\d{4})/(\\d+)");
    private static final Pattern SEQ_COMPRA = Pattern.compile("/compras/(\\d{4})/(\\d+)");
    private static final Pattern SEQ_ARQUIVO = Pattern.compile("/arquivos/(\\d+)");
    private static final Pattern SEQ_RESULTADO = Pattern.compile("/resultados/(\\d+)");
    private static final String CONFERIR = " Não dá para saber se o PNCP recebeu. Confira no portal e informe o resultado no "
            + "histórico de envios antes de enviar de novo.";
    /** Máximo de itens que o PNCP recebe em cada envio do PCA (Manual, 9.1 e 9.8). */
    static final int ITENS_POR_ENVIO = 1000;
    /** Situação do resultado do item no PNCP (Manual, 11.16). */
    private static final int RESULTADO_INFORMADO = 1;
    private static final int RESULTADO_CANCELADO = 2;
    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private final ClientePncp cliente;
    private final DominioPncpService dominio;
    private final PlanejamentoService planejamento;
    private final ProcessosService processos;
    private final UnidadePncpRepository unidades;
    private final EnvioPncpRepository envios;
    private final ItemPcaRepository itensPca;
    private final ContratosParaLicitacoes contratos;
    private final EnviosEmAberto emAberto;
    private final TransactionTemplate transacao;
    private final JsonMapper json;

    PncpService(ClientePncp cliente, DominioPncpService dominio, PlanejamentoService planejamento,
                ProcessosService processos, UnidadePncpRepository unidades, EnvioPncpRepository envios,
                ItemPcaRepository itensPca, ContratosParaLicitacoes contratos,
                EnviosEmAberto emAberto, PlatformTransactionManager transacoes, JsonMapper json) {
        this.cliente = cliente;
        this.dominio = dominio;
        this.planejamento = planejamento;
        this.processos = processos;
        this.unidades = unidades;
        this.envios = envios;
        this.itensPca = itensPca;
        this.contratos = contratos;
        this.emAberto = emAberto;
        this.transacao = new TransactionTemplate(transacoes);
        this.json = json;
    }

    public Status status() {
        return new Status(cliente.ambiente(), cliente.enderecoBase(), cliente.configurado());
    }

    // ---------- Unidades no PNCP ----------

    @Transactional(readOnly = true)
    public List<UnidadePncp> unidades() {
        return unidades.findAll();
    }

    @Transactional
    public UnidadePncp salvarUnidade(Long ugId, String cnpj, String codigo) {
        planejamento.unidade(ugId, ugId);
        Optional<UnidadePncp> atual = unidades.findByUnidadeGestoraId(ugId);
        EdicaoSimultanea.conferirExistencia(atual.orElse(null));
        UnidadePncp u = atual.orElseGet(() -> new UnidadePncp(ugId));
        u.alterar(cnpj, codigo);
        return unidades.save(u);
    }

    private UnidadePncp unidadeDa(Long ugId, String codigoUg) {
        return unidades.findByUnidadeGestoraId(ugId).filter(u -> u.getCnpjOrgao() != null).orElseThrow(() -> new RegraNegocioException(
                "Cadastre o CNPJ do órgão e o código da unidade no PNCP para a UG " + codigoUg
                        + " (Planejamento e Licitações > PNCP)."));
    }

    // ---------- Histórico ----------

    @Transactional(readOnly = true)
    public List<EnvioPncp> envios(Long pcaId, Long processoId) {
        if (pcaId != null) {
            return envios.findAllByPcaIdOrderByIdDesc(pcaId);
        }
        if (processoId != null) {
            return envios.findAllByProcessoIdOrderByIdDesc(processoId);
        }
        return envios.findAllByOrderByIdDesc(PageRequest.of(0, 200));
    }

    // ---------- Tabelas de domínio ----------

    /** Busca no PNCP as tabelas de domínio (serviços públicos de consulta) e, com todas em mãos, grava a lista atual. */
    @Transactional(propagation = Propagation.NEVER)
    public Map<String, Integer> atualizarDominios() {
        Map<Tabela, List<Codigo>> recebidas = new LinkedHashMap<>();
        for (Tabela t : Tabela.values()) {
            if (t.servico() == null) {
                continue;
            }
            Resposta resp = cliente.consultar(t.servico() + "?statusAtivo=true");
            if (!resp.sucesso()) {
                throw new RegraNegocioException("O PNCP não devolveu a tabela " + t.nome() + " (HTTP " + resp.status() + ").");
            }
            List<Codigo> lista = new ArrayList<>();
            JsonNode raiz = json.readTree(resp.corpo());
            for (JsonNode n : raiz.isArray() ? raiz : raiz.path("data")) {
                if (n.hasNonNull("id") && n.hasNonNull("nome")) {
                    String nome = n.get("nome").asString();
                    String descricao = n.path("descricao").asString("");
                    if (t == Tabela.AMPARO_LEGAL && !descricao.isBlank() && !descricao.equals(nome)) {
                        nome = nome + " (" + descricao + ")";
                    }
                    lista.add(new Codigo(n.get("id").asInt(), nome, n.path("statusAtivo").asBoolean(true)));
                }
            }
            recebidas.put(t, lista);
        }
        return transacao.execute(tx -> {
            Map<String, Integer> r = new LinkedHashMap<>();
            recebidas.forEach((t, lista) -> r.put(t.nome(), dominio.atualizar(t, lista)));
            return r;
        });
    }

    // ---------- PCA ----------

    /** Item a incluir: os campos opcionais vazios não vão. */
    private Map<String, Object> novoItemPcaJson(ItemPca i) {
        Map<String, Object> m = itemPcaJson(i);
        m.values().removeIf(Objects::isNull);
        return m;
    }

    /** Item a retificar: o PNCP só muda o que recebe, então um campo que ficou vazio vai como texto vazio. */
    private Map<String, Object> retificacaoItemPcaJson(ItemPca i) {
        Map<String, Object> m = itemPcaJson(i);
        m.replaceAll((k, v) -> v == null ? "" : v);
        m.put("justificativa", i.getJustificativaAlteracao());
        return m;
    }

    private Map<String, Object> itemPcaJson(ItemPca i) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("numeroItem", i.getNumeroItem());
        m.put("categoriaItemPca", i.getCategoriaPca());
        m.put("catalogo", i.getCatalogo());
        m.put("classificacaoCatalogo", i.getTipo().codigoPncp());
        m.put("classificacaoSuperiorCodigo", i.getClassificacaoSuperiorCodigo());
        m.put("classificacaoSuperiorNome", i.getClassificacaoSuperiorNome());
        m.put("pdmCodigo", i.getPdmCodigo());
        m.put("pdmDescricao", i.getPdmDescricao());
        m.put("codigoItem", i.getCodigoItem());
        m.put("descricao", i.getDescricao());
        m.put("unidadeFornecimento", i.getUnidadeFornecimento());
        m.put("quantidade", i.getQuantidade());
        m.put("valorUnitario", i.getValorUnitario());
        m.put("valorTotal", i.getValorTotal());
        m.put("valorOrcamentoExercicio", i.getValorOrcamentoExercicio());
        m.put("dataDesejada", i.getDataDesejada().toString());
        m.put("unidadeRequisitante", i.getUnidadeRequisitante());
        m.put("grupoContratacaoCodigo", i.getGrupoContratacaoCodigo());
        m.put("grupoContratacaoNome", i.getGrupoContratacaoNome());
        return m;
    }

    /** Uma chamada planejada: o que ela publica (alvo e versão do registro), descrição, método, caminho e corpo. */
    private record Plano(String alvo, Long versao, String descricao, String metodo, String caminho, Object corpo,
                         List<Parte> partes, Map<String, String> cabecalhos) {
    }

    private List<Plano> planoPca(Pca pca) {
        if (pca.getSituacao() == SituacaoPca.PUBLICADO) {
            return List.of();
        }
        if (pca.getSituacao() != SituacaoPca.APROVADO) {
            throw new RegraNegocioException("Aprove o PCA antes de publicar no PNCP.");
        }
        UnidadePncp u = unidadeDa(pca.getUnidadeGestora().getId(), pca.getUnidadeGestora().getCodigo());
        List<ItemPca> todos = itensPca.findAllByPcaIdOrderByNumeroItem(pca.getId());
        PlanejamentoService.exigirCompleto(todos);
        List<Plano> planos = new ArrayList<>();
        String base = "/v1/orgaos/" + u.getCnpjOrgao() + "/pca";
        List<List<ItemPca>> lotes = lotes(todos);
        if (!pca.publicado()) {
            List<ItemPca> ativos = lotes.isEmpty() ? List.of() : lotes.removeFirst();
            Map<String, Object> corpo = new LinkedHashMap<>();
            corpo.put("codigoUnidade", u.getCodigoUnidade());
            corpo.put("anoPca", pca.getAno());
            corpo.put("itensPlano", ativos.stream().map(this::novoItemPcaJson).toList());
            planos.add(new Plano("PCA", pca.getVersao(), "Publicar o PCA " + pca.getAno() + " com " + ativos.size() + " itens", "POST", base,
                    corpo, null, null));
        }
        // Na prévia da primeira publicação o PNCP ainda não deu o número do plano
        String itens = base + "/" + pca.getAno() + "/" + (pca.publicado() ? pca.getPncpSequencial() : "{sequencial}") + "/itens";
        for (List<ItemPca> novos : lotes) {
            planos.add(new Plano("PCA_ITENS:" + novos.getFirst().getNumeroItem(), pca.getVersao(), "Incluir " + novos.size() + " item(ns) no PCA publicado", "POST", itens,
                    novos.stream().map(this::novoItemPcaJson).toList(), null, null));
        }
        for (ItemPca i : todos) {
            if (!i.isExcluido() && i.getPncpSituacao() == SituacaoPncpItem.ALTERADO) {
                planos.add(new Plano("PCA_ITEM:" + i.getId(), i.getVersao(), "Retificar o item " + i.getNumeroItem(), "PATCH", itens + "/" + i.getNumeroItem(),
                        retificacaoItemPcaJson(i), null, null));
            } else if (i.isExcluido() && i.precisaEnviar()) {
                planos.add(new Plano("PCA_ITEM:" + i.getId(), i.getVersao(), "Excluir o item " + i.getNumeroItem(), "DELETE", itens + "/" + i.getNumeroItem(),
                        Map.of("justificativa", i.getJustificativaAlteracao()), null, null));
            }
        }
        return planos;
    }

    /** Itens ainda não publicados, em grupos do tamanho que o PNCP aceita por envio. */
    private static List<List<ItemPca>> lotes(List<ItemPca> itens) {
        List<ItemPca> novos = itens.stream()
                .filter(i -> !i.isExcluido() && i.getPncpSituacao() == SituacaoPncpItem.NAO_ENVIADO).toList();
        List<List<ItemPca>> r = new ArrayList<>();
        for (int i = 0; i < novos.size(); i += ITENS_POR_ENVIO) {
            r.add(novos.subList(i, Math.min(novos.size(), i + ITENS_POR_ENVIO)));
        }
        return r;
    }

    @Transactional(readOnly = true)
    public List<Operacao> previaPca(Long pcaId) {
        return previa(planoPca(planejamento.pca(pcaId)));
    }

    /** Publica ou retifica o PCA no PNCP; com tudo enviado, o PCA fica publicado e fechado para inclusões. */
    @Transactional(propagation = Propagation.NEVER)
    public Resultado enviarPca(Long pcaId) {
        transacao.executeWithoutResult(tx -> {
            Pca pca = planejamento.pca(pcaId);
            if (pca.getSituacao() == SituacaoPca.PUBLICADO) {
                throw new RegraNegocioException("O PCA " + pca.getAno() + " já está publicado no PNCP.");
            }
        });
        Resultado r = executar(pcaId, null);
        if (!r.sucesso()) {
            return r;
        }
        transacao.executeWithoutResult(tx -> fecharSeEmDia(planejamento.pca(pcaId)));
        return new Resultado(true, r.operacoes().isEmpty()
                ? "O PNCP já estava em dia. PCA marcado como publicado e fechado para inclusões."
                : r.mensagem() + " PCA publicado e fechado para inclusões.", r.operacoes());
    }

    private void fecharSeEmDia(Pca pca) {
        if (pca.getSituacao() == SituacaoPca.APROVADO && pca.publicado() && planoPca(pca).isEmpty()) {
            pca.fecharPublicado();
        }
    }

    // ---------- Contratação ----------

    private Map<String, Object> compraJson(ProcessoContratacao p, UnidadePncp u, List<ItemProcesso> itens) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("codigoUnidadeCompradora", u.getCodigoUnidade());
        m.put("tipoInstrumentoConvocatorioId", p.getInstrumentoConvocatorio());
        m.put("modalidadeId", p.getModalidade());
        m.put("modoDisputaId", p.getModoDisputa());
        m.put("numeroCompra", p.getNumeroCompra() != null ? p.getNumeroCompra() : String.valueOf(p.getNumero()));
        m.put("anoCompra", p.getAno());
        m.put("numeroProcesso", p.getProcessoAdministrativo());
        m.put("objetoCompra", p.getObjeto());
        m.put("informacaoComplementar", p.getInformacaoComplementar());
        m.put("srp", p.isSrp());
        m.put("dataAberturaProposta", dataHora(p.getDataAberturaProposta()));
        m.put("dataEncerramentoProposta", dataHora(p.getDataEncerramentoProposta()));
        m.put("amparoLegalId", p.getAmparoLegal());
        m.put("linkSistemaOrigem", p.getLinkSistemaOrigem());
        m.put("justificativaPresencial", p.getJustificativaPresencial());
        if (itens != null) {
            m.put("itensCompra", itens.stream().map(this::itemCompraJson).toList());
        }
        return m;
    }

    private Map<String, Object> itemCompraJson(ItemProcesso i) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("numeroItem", i.getNumeroItem());
        m.put("materialOuServico", i.getTipo().letra());
        m.put("tipoBeneficioId", i.getTipoBeneficio());
        m.put("incentivoProdutivoBasico", false);
        m.put("descricao", i.getDescricao());
        m.put("quantidade", i.getQuantidade());
        m.put("unidadeMedida", i.getUnidadeMedida());
        m.put("valorUnitarioEstimado", i.getValorUnitarioEstimado());
        m.put("valorTotal", i.valorTotalEstimado());
        m.put("criterioJulgamentoId", i.getCriterioJulgamento());
        m.put("orcamentoSigiloso", i.isOrcamentoSigiloso());
        m.put("aplicabilidadeMargemPreferenciaNormal", false);
        m.put("aplicabilidadeMargemPreferenciaAdicional", false);
        m.put("percentualMargemPreferenciaNormal", null);
        m.put("percentualMargemPreferenciaAdicional", null);
        if (i.getCodigoCatalogo() != null) {
            m.put("catalogoCodigoItem", i.getCodigoCatalogo());
        }
        return m;
    }

    private Map<String, Object> resultadoJson(ItemProcesso i, Pessoa f, boolean srp) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("quantidadeHomologada", i.getQuantidadeHomologada());
        m.put("valorUnitarioHomologado", i.getValorUnitarioHomologado());
        m.put("valorTotalHomologado", i.valorTotalHomologado());
        m.put("percentualDesconto", i.percentualDesconto());
        m.put("tipoPessoaId", "FISICA".equals(f.tipoPessoa()) ? "PF" : "PJ");
        m.put("niFornecedor", f.documento());
        m.put("nomeRazaoSocialFornecedor", f.nome().length() > 100 ? f.nome().substring(0, 100) : f.nome());
        m.put("porteFornecedorId", i.getPorteFornecedor() == null ? 5 : i.getPorteFornecedor());
        m.put("codigoPais", "BRA");
        m.put("indicadorSubcontratacao", false);
        if (srp) {
            m.put("ordemClassificacaoSrp", 1);
        }
        m.put("dataResultado", i.getDataResultado().toString());
        m.put("aplicacaoMargemPreferencia", false);
        boolean meEpp = i.getTipoBeneficio() <= 3 && i.getPorteFornecedor() != null && i.getPorteFornecedor() <= 2;
        m.put("aplicacaoBeneficioMeEpp", meEpp);
        m.put("aplicacaoCriterioDesempate", false);
        return m;
    }

    private static String dataHora(LocalDateTime d) {
        return d == null ? null : d.format(DATA_HORA);
    }

    private List<Plano> planoContratacao(ProcessoContratacao p) {
        if (p.getFase() == Fase.PREPARATORIA) {
            throw new RegraNegocioException("O processo ainda está na fase preparatória: publique no PNCP ao divulgar.");
        }
        UnidadePncp u = unidadeDa(p.getUnidadeGestora().getId(), p.getUnidadeGestora().getCodigo());
        List<ItemProcesso> itens = processos.itens(p.getId());
        List<ArquivoProcesso> arquivos = processos.arquivos(p.getId());
        String base = "/v1/orgaos/" + u.getCnpjOrgao() + "/compras";
        List<Plano> planos = new ArrayList<>();
        List<ArquivoProcesso> pendentes = new ArrayList<>(arquivos.stream().filter(a -> !a.enviado()).toList());
        if (!p.publicado()) {
            int tipoPrincipal = p.getInstrumentoConvocatorio() == 1 ? 2 : 1;
            ArquivoProcesso principal = pendentes.stream().filter(a -> a.getTipoDocumento() == tipoPrincipal).findFirst()
                    .orElse(pendentes.isEmpty() ? null : pendentes.getFirst());
            if (principal == null) {
                throw new RegraNegocioException("Anexe o " + (tipoPrincipal == 2 ? "edital" : "aviso ou ato de contratação direta")
                        + " (aba Arquivos): o PNCP só aceita a contratação com o documento.");
            }
            pendentes.remove(principal);
            Map<String, Object> compra = compraJson(p, u, itens);
            List<Parte> partes = List.of(
                    new Parte("compra", "compra.json", "application/json", json.writeValueAsBytes(compra)),
                    new Parte("documento", principal.getNomeArquivo(), principal.getTipoConteudo(), principal.getConteudo()));
            planos.add(new Plano("COMPRA:" + principal.getId(), p.getVersao(), "Publicar a contratação com o documento “" + principal.getTitulo() + "”", "POST", base,
                    compra, partes, cabecalhosDocumento(principal)));
        } else if (p.isPncpPendente()) {
            Map<String, Object> corpo = compraJson(p, u, null);
            corpo.put("situacaoCompraId", p.getSituacao().codigoPncp());
            corpo.put("justificativa", p.getMotivoSituacao() != null ? corta(p.getMotivoSituacao(), 255)
                    : "Atualização dos dados da contratação pelo sistema de origem.");
            planos.add(new Plano("COMPRA_DADOS", p.getVersao(), "Retificar a contratação (dados e situação)", "PATCH", caminhoCompra(base, p),
                    corpo, null, null));
        }
        for (ArquivoProcesso a : pendentes) {
            planos.add(new Plano("ARQUIVO:" + a.getId(), a.getVersao(), "Publicar o documento “" + a.getTitulo() + "”", "POST", "@compra/arquivos", null,
                    List.of(new Parte("arquivo", a.getNomeArquivo(), a.getTipoConteudo(), a.getConteudo())),
                    cabecalhosDocumento(a)));
        }
        Map<Long, Pessoa> fornecedores = contratos.fornecedores(itens.stream().map(ItemProcesso::getFornecedorId)
                .filter(Objects::nonNull).toList());
        for (ItemProcesso i : itens) {
            String caminhoItem = "@compra/itens/" + i.getNumeroItem();
            if (p.publicado() && !i.isPncpEnviado()) {
                planos.add(new Plano("ITEM_NOVO:" + i.getId(), i.getVersao(), "Incluir o item " + i.getNumeroItem() + " na contratação",
                        "POST", "@compra/itens", List.of(itemCompraJson(i)), null, null));
            } else if (i.isPncpDadosPendentes()) {
                Map<String, Object> corpo = itemCompraJson(i);
                corpo.remove("numeroItem");
                if (i.getSituacao() == SituacaoItem.EM_ANDAMENTO) {
                    corpo.put("situacaoCompraItemId", i.getSituacao().codigoPncp());
                }
                corpo.put("justificativa", "Atualização dos dados do item pelo sistema de origem.");
                planos.add(new Plano("ITEM_DADOS:" + i.getId(), i.getVersao(), "Retificar o item " + i.getNumeroItem(), "PATCH",
                        caminhoItem, corpo, null, null));
            }
            if (i.resultadoACancelar()) {
                planos.add(new Plano("ITEM_CANCELA:" + i.getId(), i.getVersao(), "Cancelar o resultado do item " + i.getNumeroItem(),
                        "PUT", caminhoItem + "/resultados/" + i.getPncpResultadoSequencial(), cancelamentoJson(p, i), null, null));
            }
            if (i.isPncpResultadoEnviado() || i.getSituacao() == SituacaoItem.EM_ANDAMENTO) {
                continue;
            }
            if (i.getSituacao() == SituacaoItem.HOMOLOGADO) {
                Pessoa f = fornecedores.get(i.getFornecedorId());
                Map<String, Object> corpo = resultadoJson(i, f, p.isSrp());
                boolean retifica = i.getPncpResultadoSequencial() != null;
                if (retifica) {
                    corpo.put("situacaoCompraItemResultadoId", RESULTADO_INFORMADO);
                    corpo.put("justificativa", "Correção do resultado do item pelo sistema de origem.");
                }
                planos.add(new Plano("ITEM:" + i.getId(), i.getVersao(), (retifica ? "Retificar o resultado do item " : "Resultado do item ")
                        + i.getNumeroItem() + " (" + f.nome() + ")", retifica ? "PUT" : "POST",
                        caminhoItem + "/resultados" + (retifica ? "/" + i.getPncpResultadoSequencial() : ""), corpo, null, null));
            } else {
                Map<String, Object> corpo = new LinkedHashMap<>();
                corpo.put("situacaoCompraItemId", i.getSituacao().codigoPncp());
                corpo.put("justificativa", "Item " + i.getSituacao().name().toLowerCase() + " no processo "
                        + p.getProcessoAdministrativo() + ".");
                planos.add(new Plano("ITEM:" + i.getId(), i.getVersao(), "Situação do item " + i.getNumeroItem() + ": " + i.getSituacao().name().toLowerCase(),
                        "PATCH", caminhoItem, corpo, null, null));
            }
        }
        return planos;
    }

    /** O PNCP cancela o resultado recebendo de novo os dados dele: saem do último envio aceito. */
    private Map<String, Object> cancelamentoJson(ProcessoContratacao p, ItemProcesso i) {
        EnvioPncp ultimo = envios.findFirstByProcessoIdAndAlvoAndSituacaoOrderByIdDesc(p.getId(), "ITEM:" + i.getId(), SituacaoEnvio.CONCLUIDO)
                .filter(e -> e.getEndereco().contains("/resultados") && e.getConteudo() != null)
                .orElseThrow(() -> new RegraNegocioException("O GRP não tem os dados do resultado do item " + i.getNumeroItem()
                        + " publicado no PNCP. Cancele o resultado no portal e use “Corrigir o registro do PNCP”."));
        Map<String, Object> m = new LinkedHashMap<>();
        json.readTree(ultimo.getConteudo()).properties().forEach(c -> m.put(c.getKey(), c.getValue()));
        m.put("situacaoCompraItemResultadoId", RESULTADO_CANCELADO);
        m.put("justificativa", "Resultado do item desfeito no sistema de origem.");
        m.put("dataCancelamento", dataHora(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS)));
        m.put("motivoCancelamento", "Resultado do item desfeito no sistema de origem.");
        return m;
    }

    private static String caminhoCompra(String base, ProcessoContratacao p) {
        return base + "/" + p.getPncpAno() + "/" + p.getPncpSequencial();
    }

    private static Map<String, String> cabecalhosDocumento(ArquivoProcesso a) {
        return Map.of("Titulo-Documento", corta(a.getTitulo(), 255), "Tipo-Documento-Id", String.valueOf(a.getTipoDocumento()));
    }

    @Transactional(readOnly = true)
    public List<Operacao> previaContratacao(Long processoId) {
        ProcessoContratacao p = processos.processo(processoId);
        return previa(planoContratacao(p), p);
    }

    @Transactional(propagation = Propagation.NEVER)
    public Resultado enviarContratacao(Long processoId) {
        return executar(null, processoId);
    }

    // ---------- Execução ----------

    private List<Operacao> previa(List<Plano> planos) {
        return previa(planos, null);
    }

    private List<Operacao> previa(List<Plano> planos, ProcessoContratacao p) {
        return planos.stream().map(pl -> new Operacao(pl.descricao(), pl.metodo(), endereco(pl, p, true),
                conteudo(pl), null, null, null)).toList();
    }

    private String endereco(Plano pl, ProcessoContratacao p, boolean previa) {
        String c = pl.caminho();
        if (c.startsWith("@compra")) {
            if (p == null || !p.publicado()) {
                if (!previa) {
                    throw new RegraNegocioException("A contratação ainda não tem número no PNCP.");
                }
                return "/v1/orgaos/{cnpj}/compras/{ano}/{sequencial}" + c.substring("@compra".length());
            }
            UnidadePncp u = unidadeDa(p.getUnidadeGestora().getId(), p.getUnidadeGestora().getCodigo());
            return caminhoCompra("/v1/orgaos/" + u.getCnpjOrgao() + "/compras", p) + c.substring("@compra".length());
        }
        return c;
    }

    private String conteudo(Plano pl) {
        String corpo = pl.corpo() == null ? null : json.writerWithDefaultPrettyPrinter().writeValueAsString(pl.corpo());
        if (pl.partes() == null) {
            return corpo;
        }
        StringBuilder sb = new StringBuilder(corpo == null ? "" : corpo + "\n");
        pl.partes().stream().filter(pt -> !"application/json".equals(pt.tipoConteudo()))
                .forEach(pt -> sb.append("[arquivo ").append(pt.nome()).append(": ").append(pt.nomeArquivo())
                        .append(", ").append(pt.conteudo().length).append(" bytes]\n"));
        pl.cabecalhos().forEach((k, v) -> sb.append(k).append(": ").append(v).append('\n'));
        return sb.toString().strip();
    }

    /** Chamada pronta para sair, já gravada como ENVIANDO; não depende mais do banco. */
    private record Chamada(Long envioId, String alvo, String descricao, String metodo, String endereco, String conteudo,
                           String corpo, List<Parte> partes, Map<String, String> cabecalhos) {
        Operacao operacao(Integer status, String resposta, boolean sucesso) {
            return new Operacao(descricao, metodo, endereco, conteudo, status, resposta, sucesso);
        }
    }

    private Resultado executar(Long pcaId, Long processoId) {
        return executar(pcaId, processoId, () -> processoId == null ? planoPca(planejamento.pca(pcaId))
                : planoContratacao(processos.processo(processoId)));
    }

    /** @param planejar o que falta enviar, calculado de novo a cada chamada, dentro da transação que a grava */
    private Resultado executar(Long pcaId, Long processoId, Supplier<List<Plano>> planejar) {
        Set<String> enviados = new HashSet<>();
        List<Operacao> feitas = new ArrayList<>();
        Chamada c;
        while ((c = preparar(pcaId, processoId, planejar, enviados)) != null) {
            enviados.add(c.alvo());
            Long envioId = c.envioId();
            Resposta r;
            try {
                r = c.partes() != null ? cliente.multipart(c.endereco(), c.partes(), c.cabecalhos())
                        : cliente.json(c.metodo(), c.endereco(), c.corpo());
            } catch (FalhaDeComunicacao e) {
                boolean incerto = e.podeTerChegado() && !repetivel(c.metodo());
                responder(envioId, incerto ? SituacaoEnvio.INCERTO : SituacaoEnvio.RECUSADO, null, e.getMessage());
                feitas.add(c.operacao(null, e.getMessage(), false));
                return new Resultado(false, e.getMessage() + (incerto ? CONFERIR : " Tente de novo mais tarde."), feitas);
            } catch (RuntimeException e) {
                // Nada saiu do GRP (ex.: o PNCP recusou o login)
                responder(envioId, SituacaoEnvio.RECUSADO, null, e.getMessage());
                throw e;
            }
            String resposta = r.corpo() == null || r.corpo().isBlank() ? r.location() : r.corpo();
            feitas.add(c.operacao(r.status(), resposta, r.sucesso()));
            if (!r.sucesso()) {
                boolean incerto = r.status() >= 500 && !repetivel(c.metodo());
                responder(envioId, incerto ? SituacaoEnvio.INCERTO : SituacaoEnvio.RECUSADO, r.status(), resposta);
                return new Resultado(false, (incerto ? "O PNCP respondeu com erro interno: " : "O PNCP recusou: ") + c.descricao()
                        + " (HTTP " + r.status() + "). " + mensagemDoPncp(r.corpo()) + (incerto ? CONFERIR : ""), feitas);
            }
            boolean semNumero = !Boolean.TRUE.equals(comNovaTentativa(() -> aceitar(envioId, r, resposta)));
            if (semNumero) {
                return new Resultado(false, "O PNCP aceitou “" + c.descricao() + "”, mas não devolveu o número da publicação."
                        + CONFERIR, feitas);
            }
        }
        return feitas.isEmpty() ? new Resultado(true, "Nada pendente: o PNCP já está em dia.", feitas)
                : new Resultado(true, "Enviado ao PNCP (" + feitas.size() + " operação(ões)).", feitas);
    }

    /** Grava a próxima chamada pendente antes de ela sair; null quando não há mais nada a enviar. */
    private Chamada preparar(Long pcaId, Long processoId, Supplier<List<Plano>> planejar, Set<String> enviados) {
        try {
            return transacao.execute(tx -> {
                ProcessoContratacao p = processoId == null ? null : processos.processo(processoId);
                List<Plano> planos = planejar.get();
                if (!cliente.configurado()) {
                    throw new RegraNegocioException("O usuário do PNCP não está configurado no servidor do GRP "
                            + "(GRP_PNCP_USUARIO e GRP_PNCP_SENHA). Confira a prévia do envio enquanto isso.");
                }
                if (p == null) {
                    emAberto.exigirNenhumDoPca(pcaId);
                } else {
                    emAberto.exigirNenhumDoProcesso(processoId);
                }
                Plano pl = planos.stream().filter(x -> !enviados.contains(x.alvo())).findFirst().orElse(null);
                if (pl == null) {
                    return null;
                }
                String endereco = endereco(pl, p, false);
                String conteudo = conteudo(pl);
                EnvioPncp e = envios.saveAndFlush(new EnvioPncp(pl.descricao(), pcaId, processoId, pl.alvo(), pl.versao(),
                        cliente.ambiente(), pl.metodo(), cliente.enderecoBase() + endereco, conteudo));
                return new Chamada(e.getId(), pl.alvo(), pl.descricao(), pl.metodo(), endereco, conteudo,
                        pl.corpo() == null ? null : json.writeValueAsString(pl.corpo()), pl.partes(), pl.cabecalhos());
            });
        } catch (DataIntegrityViolationException e) {
            throw new RegraNegocioException("Outra pessoa está enviando ao PNCP agora. Aguarde e atualize a página.");
        }
    }

    /** Repetir uma retificação dá no mesmo resultado; repetir uma inclusão pode publicar em duplicidade. */
    private static boolean repetivel(String metodo) {
        return "PATCH".equals(metodo) || "PUT".equals(metodo);
    }

    private void responder(Long envioId, SituacaoEnvio situacao, Integer status, String resposta) {
        transacao.executeWithoutResult(tx -> envio(envioId).responder(situacao, status, resposta));
    }

    /**
     * Grava o aceite do PNCP e marca como enviado o que a chamada publicou. Falso se faltou o número da
     * publicação: o envio fica para conferência, para o número ser informado à mão.
     */
    private boolean aceitar(Long envioId, Resposta r, String resposta) {
        EnvioPncp e = envio(envioId);
        String local = local(r);
        String alvo = e.getAlvo();
        Integer ano = null;
        Integer sequencial = null;
        if (alvo.equals("PCA") || alvo.startsWith("COMPRA:")) {
            Matcher m = (alvo.equals("PCA") ? SEQ_PCA : SEQ_COMPRA).matcher(local);
            if (!m.find()) {
                e.responder(SituacaoEnvio.INCERTO, r.status(), resposta);
                return false;
            }
            ano = Integer.valueOf(m.group(1));
            sequencial = Integer.valueOf(m.group(2));
        } else if (alvo.startsWith("ARQUIVO:") || alvo.startsWith("ITEM:")) {
            Matcher m = (alvo.startsWith("ITEM:") ? SEQ_RESULTADO : SEQ_ARQUIVO).matcher(local);
            sequencial = m.find() ? Integer.valueOf(m.group(1)) : null;
        }
        marcarEnviado(e, ano, sequencial);
        e.responder(SituacaoEnvio.CONCLUIDO, r.status(), resposta);
        return true;
    }

    /** Marca como enviado o que a chamada publicou. O que mudou durante o envio continua pendente. */
    private void marcarEnviado(EnvioPncp e, Integer ano, Integer sequencial) {
        String alvo = e.getAlvo();
        int sep = alvo.indexOf(':');
        Long id = sep < 0 ? null : Long.valueOf(alvo.substring(sep + 1));
        if (e.getPcaId() != null) {
            // Com um envio em aberto o PCA não reabre, então os itens são os mesmos que saíram
            List<ItemPca> itens = itensPca.findAllByPcaIdOrderByNumeroItem(e.getPcaId());
            switch (sep < 0 ? alvo : alvo.substring(0, sep)) {
                case "PCA" -> {
                    planejamento.pca(e.getPcaId()).publicadoNoPncp(sequencial);
                    lotes(itens).stream().findFirst().ifPresent(l -> l.forEach(ItemPca::enviadoAoPncp));
                }
                // Os grupos saem em ordem: o que acabou de sair é sempre o primeiro dos pendentes
                case "PCA_ITENS" -> lotes(itens).stream().findFirst().ifPresent(l -> l.forEach(ItemPca::enviadoAoPncp));
                case "PCA_EXCLUIR" -> retirar(planejamento.pca(e.getPcaId()), itens);
                case "PCA_ITEM" -> itens.stream().filter(i -> i.getId().equals(id)).forEach(ItemPca::enviadoAoPncp);
                default -> throw new IllegalStateException("Alvo desconhecido: " + alvo);
            }
            return;
        }
        ProcessoContratacao p = processos.processo(e.getProcessoId());
        switch (sep < 0 ? alvo : alvo.substring(0, sep)) {
            case "COMPRA" -> {
                boolean mudou = p.getVersao() != e.getVersaoAlvo();
                p.publicadoNoPncp(ano, sequencial);
                if (mudou) {
                    p.alteradoDuranteEnvio();
                }
                processos.arquivo(p.getId(), id).enviadoAoPncp(1);
                // O que entrou ou mudou nos itens enquanto a contratação era enviada ainda precisa ir
                processos.itens(p.getId()).stream().filter(i -> i.getCriadoEm().isBefore(e.getCriadoEm())
                        && (i.getAlteradoEm() == null || i.getAlteradoEm().isBefore(e.getCriadoEm()))).forEach(ItemProcesso::dadosEnviados);
            }
            case "COMPRA_EXCLUIR" -> retirar(p);
            case "ARQUIVO_EXCLUIR" -> processos.apagarArquivo(processos.arquivo(p.getId(), id));
            case "ITEM_NOVO", "ITEM_DADOS" -> {
                ItemProcesso i = processos.item(p.getId(), id);
                boolean mudou = i.getVersao() != e.getVersaoAlvo();
                i.dadosEnviados();
                if (mudou) {
                    i.dadosAlteradosDuranteEnvio();
                }
            }
            case "ITEM_CANCELA" -> processos.item(p.getId(), id).resultadoCancelado();
            case "COMPRA_DADOS" -> {
                if (p.getVersao() == e.getVersaoAlvo()) {
                    p.sincronizadoNoPncp();
                }
            }
            case "ARQUIVO" -> processos.arquivo(p.getId(), id).enviadoAoPncp(sequencial);
            case "ITEM" -> {
                ItemProcesso i = processos.item(p.getId(), id);
                if (e.getEndereco().contains("/resultados")) {
                    i.resultadoNoPncp(sequencial);
                }
                if (i.getVersao() == e.getVersaoAlvo()) {
                    i.resultadoEnviado();
                }
            }
            default -> throw new IllegalStateException("Alvo desconhecido: " + alvo);
        }
    }

    // ---------- Administrador Geral: desfazer e corrigir publicações ----------

    private static void retirar(Pca pca, List<ItemPca> itens) {
        pca.retiradoDoPncp();
        itens.forEach(ItemPca::retiradoDoPncp);
    }

    private void retirar(ProcessoContratacao p) {
        p.retiradoDoPncp();
        processos.arquivos(p.getId()).forEach(ArquivoProcesso::retiradoDoPncp);
        processos.itens(p.getId()).forEach(ItemProcesso::retiradoDoPncp);
    }

    private static void exigirLiberacao(Area area, String recusa, String consequencia) {
        Liberacao.exigir(Trava.PNCP_PUBLICADO, area, recusa, consequencia);
    }

    /** O texto que vai ao PNCP como justificativa é o mesmo que fica na auditoria. */
    private static Map<String, Object> justificativa() {
        return Map.of("justificativa", corta(Liberacao.justificativaUsada(), 255));
    }

    /** Exclui a contratação inteira do PNCP. O processo continua no GRP, como não publicado. */
    @Transactional(propagation = Propagation.NEVER)
    public Resultado excluirContratacao(Long processoId) {
        transacao.executeWithoutResult(tx -> {
            ProcessoContratacao p = processos.processo(processoId);
            if (!p.publicado()) {
                throw new RegraNegocioException("A contratação não está publicada no PNCP.");
            }
            exigirLiberacao(Area.LICITACOES, "Só o Administrador Geral pode excluir uma contratação do PNCP.",
                    "A contratação " + p.numeroAno() + " será excluída do PNCP (" + cliente.ambiente().toLowerCase() + "), com "
                            + "documentos e resultados. A justificativa vai para o portal. No GRP o processo continua, como não publicado.");
        });
        return terminar(executar(null, processoId, () -> {
            ProcessoContratacao p = processos.processo(processoId);
            return !p.publicado() ? List.of() : List.of(new Plano("COMPRA_EXCLUIR", p.getVersao(), "Excluir a contratação", "DELETE", "@compra",
                    justificativa(), null, null));
        }), "Contratação excluída do PNCP.");
    }

    /** Exclui do PNCP e do GRP um documento já publicado. */
    @Transactional(propagation = Propagation.NEVER)
    public Resultado excluirArquivo(Long processoId, Long arquivoId) {
        boolean soNoGrp = Boolean.TRUE.equals(transacao.execute(tx -> {
            ArquivoProcesso a = processos.arquivo(processoId, arquivoId);
            if (!a.enviado()) {
                throw new RegraNegocioException("O arquivo não está no PNCP: exclua direto na lista.");
            }
            boolean semNumero = a.getPncpSequencial() == null || !processos.processo(processoId).publicado();
            exigirLiberacao(Area.LICITACOES, "O arquivo já foi publicado no PNCP e não pode ser excluído aqui.",
                    semNumero ? "O GRP não sabe o número do documento “" + a.getTitulo() + "” no PNCP. Ele será apagado só no GRP: "
                            + "exclua também no portal."
                            : "O documento “" + a.getTitulo() + "” será excluído do PNCP (" + cliente.ambiente().toLowerCase()
                            + ") e do GRP. A justificativa vai para o portal.");
            if (semNumero) {
                emAberto.exigirNenhumDoProcesso(processoId);
                processos.apagarArquivo(a);
            }
            return semNumero;
        }));
        if (soNoGrp) {
            return new Resultado(true, "Documento excluído do GRP. Exclua também no portal do PNCP.", List.of());
        }
        return terminar(executar(null, processoId, () -> processos.arquivos(processoId).stream()
                .filter(a -> a.getId().equals(arquivoId) && a.enviado()).map(a -> new Plano("ARQUIVO_EXCLUIR:" + a.getId(), a.getVersao(),
                        "Excluir o documento “" + a.getTitulo() + "”", "DELETE", "@compra/arquivos/" + a.getPncpSequencial(),
                        justificativa(), null, null)).toList()), "Documento excluído do PNCP e do GRP.");
    }

    /** Exclui o PCA inteiro do PNCP. O plano continua no GRP, aprovado e não publicado. */
    @Transactional(propagation = Propagation.NEVER)
    public Resultado excluirPca(Long pcaId) {
        transacao.executeWithoutResult(tx -> {
            Pca pca = planejamento.pca(pcaId);
            if (!pca.publicado()) {
                throw new RegraNegocioException("O PCA não está publicado no PNCP.");
            }
            exigirLiberacao(Area.PCA, "Só o Administrador Geral pode excluir um PCA do PNCP.",
                    "O PCA " + pca.getAno() + " será excluído do PNCP (" + cliente.ambiente().toLowerCase() + ") com todos os itens. A "
                            + "justificativa vai para o portal. No GRP o plano continua, como não publicado.");
        });
        return terminar(executar(pcaId, null, () -> {
            Pca pca = planejamento.pca(pcaId);
            if (!pca.publicado()) {
                return List.of();
            }
            UnidadePncp u = unidadeDa(pca.getUnidadeGestora().getId(), pca.getUnidadeGestora().getCodigo());
            return List.of(new Plano("PCA_EXCLUIR", pca.getVersao(), "Excluir o PCA " + pca.getAno(), "DELETE",
                    "/v1/orgaos/" + u.getCnpjOrgao() + "/pca/" + pca.getAno() + "/" + pca.getPncpSequencial(), justificativa(), null, null));
        }), "PCA excluído do PNCP.");
    }

    private static Resultado terminar(Resultado r, String mensagem) {
        return r.sucesso() ? new Resultado(true, mensagem, r.operacoes()) : r;
    }

    /**
     * Acerta o que o GRP guarda sobre a publicação, sem enviar nada: quando ela foi feita, mudada ou excluída direto no
     * portal. Sem número, o GRP passa a tratar como não publicado.
     */
    @Transactional
    public void corrigirContratacao(Long processoId, Integer ano, Integer numero) {
        ProcessoContratacao p = processos.processo(processoId);
        if (numero != null && (numero <= 0 || ano == null || ano < 2021 || ano > 2100)) {
            throw new RegraNegocioException("Informe o ano e o número da contratação que aparecem no PNCP.");
        }
        if (numero == null && !p.publicado()) {
            throw new RegraNegocioException("O GRP já trata a contratação como não publicada.");
        }
        emAberto.exigirNenhumDoProcesso(processoId);
        exigirLiberacao(Area.LICITACOES, "Só o Administrador Geral pode corrigir o registro do PNCP.", numero == null
                ? "O GRP vai tratar a contratação como não publicada. Se ela ainda estiver no portal, o próximo envio sai em duplicidade."
                : "O GRP vai tratar a contratação como publicada com o número " + numero + "/" + ano + ", com os dados, itens e "
                        + "documentos atuais. Os próximos envios mudam essa publicação no portal.");
        if (numero == null) {
            retirar(p);
            return;
        }
        boolean nova = !p.publicado();
        p.publicadoNoPncp(ano, numero);
        if (nova) {
            processos.arquivos(processoId).forEach(a -> a.enviadoAoPncp(null));
            processos.itens(processoId).forEach(ItemProcesso::dadosEnviados);
        }
    }

    /** O mesmo que {@link #corrigirContratacao}, para o PCA (o ano é o do plano). */
    @Transactional
    public void corrigirPca(Long pcaId, Integer numero) {
        Pca pca = planejamento.pca(pcaId);
        if (numero != null && numero <= 0) {
            throw new RegraNegocioException("Informe o número do PCA que aparece no PNCP.");
        }
        if (numero == null && !pca.publicado()) {
            throw new RegraNegocioException("O GRP já trata o PCA como não publicado.");
        }
        emAberto.exigirNenhumDoPca(pcaId);
        exigirLiberacao(Area.PCA, "Só o Administrador Geral pode corrigir o registro do PNCP.", numero == null
                ? "O GRP vai tratar o PCA como não publicado. Se ele ainda estiver no portal, o próximo envio sai em duplicidade."
                : "O GRP vai tratar o PCA como publicado com o número " + numero + ", com os itens atuais. Os próximos envios mudam "
                        + "essa publicação no portal.");
        List<ItemPca> itens = itensPca.findAllByPcaIdOrderByNumeroItem(pcaId);
        if (numero == null) {
            retirar(pca, itens);
            return;
        }
        boolean nova = !pca.publicado();
        pca.publicadoNoPncp(numero);
        if (nova) {
            itens.stream().filter(i -> !i.isExcluido()).forEach(ItemPca::enviadoAoPncp);
            fecharSeEmDia(pca);
        }
    }

    /** O aceite do PNCP não pode se perder porque alguém salvou o mesmo registro no mesmo instante. */
    private <T> T comNovaTentativa(Supplier<T> gravacao) {
        for (int i = 1; ; i++) {
            try {
                return transacao.execute(tx -> gravacao.get());
            } catch (ConcurrencyFailureException e) {
                if (i == 5) {
                    throw e;
                }
            }
        }
    }

    private EnvioPncp envio(Long id) {
        return envios.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Envio não encontrado."));
    }

    /**
     * Resultado da conferência no portal de um envio sem confirmação. Recebido: marca como enviado (na primeira
     * publicação, com o ano e o número que o portal mostra). Não recebido: libera para enviar de novo.
     */
    @Transactional
    public EnvioPncp conferirEnvio(Long pcaId, Long processoId, Long envioId, boolean recebido, Integer ano, Integer numero) {
        EnvioPncp e = envio(envioId);
        if (!Objects.equals(e.getPcaId(), pcaId) || !Objects.equals(e.getProcessoId(), processoId)) {
            throw new RecursoNaoEncontradoException("Envio não encontrado.");
        }
        e.conferir(recebido);
        if (recebido) {
            boolean primeira = e.primeiraPublicacao();
            if (primeira && (numero == null || numero <= 0)) {
                throw new RegraNegocioException("Informe o número da publicação que aparece no PNCP.");
            }
            if (primeira && processoId != null && (ano == null || ano < 2021 || ano > 2100)) {
                throw new RegraNegocioException("Informe o ano da contratação que aparece no PNCP.");
            }
            marcarEnviado(e, ano, primeira ? numero : null);
            if (pcaId != null) {
                fecharSeEmDia(planejamento.pca(pcaId));
            }
        }
        return e;
    }

    private String mensagemDoPncp(String corpo) {
        if (corpo == null || corpo.isBlank()) {
            return "";
        }
        try {
            JsonNode n = json.readTree(corpo);
            String m = n.path("message").asString(n.path("detail").asString(n.path("erros").toString()));
            return m == null ? "" : corta(m, 500);
        } catch (RuntimeException e) {
            return corta(corpo, 500);
        }
    }

    private static String local(Resposta r) {
        return r.location() != null ? r.location() : r.corpo() == null ? "" : r.corpo();
    }

    private static String corta(String s, int max) {
        return s.length() > max ? s.substring(0, max) : s;
    }

    /** Pendências com o PNCP para o painel: PCAs e processos com algo a enviar. */
    @Transactional(readOnly = true)
    public boolean pcaPendente(Pca pca) {
        if (pca.getSituacao() != SituacaoPca.APROVADO) {
            return false;
        }
        return !pca.publicado() || itensPca.findAllByPcaIdOrderByNumeroItem(pca.getId()).stream().anyMatch(ItemPca::precisaEnviar);
    }

    @Transactional(readOnly = true)
    public boolean processoPendente(ProcessoContratacao p) {
        if (p.getFase() == Fase.PREPARATORIA) {
            return false;
        }
        return !p.publicado() || p.isPncpPendente()
                || processos.arquivos(p.getId()).stream().anyMatch(a -> !a.enviado())
                || processos.itens(p.getId()).stream().anyMatch(ItemProcesso::pendenteNoPncp);
    }
}
