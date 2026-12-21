package br.gov.sp.defensoria.grp.licitacoes.aplicacao;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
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
import br.gov.sp.defensoria.grp.licitacoes.dominio.UnidadePncp;
import br.gov.sp.defensoria.grp.licitacoes.pncp.ClientePncp;
import br.gov.sp.defensoria.grp.licitacoes.pncp.ClientePncp.Parte;
import br.gov.sp.defensoria.grp.licitacoes.pncp.ClientePncp.Resposta;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Publicação e sincronização com o PNCP (Manual de Integração v2.6): PCA (seção 9), contratação com
 * documentos (11.1 e 11.6), retificação e situação (11.3), situação dos itens (11.12) e resultados (11.15).
 * Cada chamada fica registrada com o que foi enviado e o que o portal respondeu. Um envio que falha no
 * meio para ali; o que já foi aceito fica marcado, e o próximo envio continua de onde parou.
 */
@Service
@Transactional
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
    private static final DateTimeFormatter DATA_HORA = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    private final ClientePncp cliente;
    private final DominioPncpService dominio;
    private final PlanejamentoService planejamento;
    private final ProcessosService processos;
    private final UnidadePncpRepository unidades;
    private final EnvioPncpRepository envios;
    private final ItemPcaRepository itensPca;
    private final ContratosParaLicitacoes contratos;
    private final JsonMapper json;

    PncpService(ClientePncp cliente, DominioPncpService dominio, PlanejamentoService planejamento,
                ProcessosService processos, UnidadePncpRepository unidades, EnvioPncpRepository envios,
                ItemPcaRepository itensPca, ContratosParaLicitacoes contratos, JsonMapper json) {
        this.cliente = cliente;
        this.dominio = dominio;
        this.planejamento = planejamento;
        this.processos = processos;
        this.unidades = unidades;
        this.envios = envios;
        this.itensPca = itensPca;
        this.contratos = contratos;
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

    public UnidadePncp salvarUnidade(Long ugId, String cnpj, String codigo) {
        planejamento.unidade(ugId, ugId);
        UnidadePncp u = unidades.findByUnidadeGestoraId(ugId).orElseGet(() -> new UnidadePncp(ugId));
        u.alterar(cnpj, codigo);
        return unidades.save(u);
    }

    private UnidadePncp unidadeDa(Long ugId, String codigoUg) {
        return unidades.findByUnidadeGestoraId(ugId).orElseThrow(() -> new RegraNegocioException(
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

    /** Busca no PNCP as tabelas de domínio (serviços públicos de consulta) e grava a lista atual. */
    public Map<String, Integer> atualizarDominios() {
        Map<String, Integer> r = new LinkedHashMap<>();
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
            r.put(t.nome(), dominio.atualizar(t, lista));
        }
        return r;
    }

    // ---------- PCA ----------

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

    /** Uma chamada planejada: descrição, método, caminho, corpo e o que fazer quando der certo. */
    private record Plano(String descricao, String metodo, String caminho, Object corpo, List<Parte> partes,
                         Map<String, String> cabecalhos, Consumer<Resposta> aoConcluir) {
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
        List<Plano> planos = new ArrayList<>();
        String base = "/v1/orgaos/" + u.getCnpjOrgao() + "/pca";
        if (!pca.publicado()) {
            List<ItemPca> ativos = todos.stream().filter(i -> !i.isExcluido()).toList();
            Map<String, Object> corpo = new LinkedHashMap<>();
            corpo.put("codigoUnidade", u.getCodigoUnidade());
            corpo.put("anoPca", pca.getAno());
            corpo.put("itensPlano", ativos.stream().map(this::itemPcaJson).toList());
            planos.add(new Plano("Publicar o PCA " + pca.getAno() + " com " + ativos.size() + " itens", "POST", base,
                    corpo, null, null, r -> {
                        pca.publicadoNoPncp(sequencial(SEQ_PCA, r));
                        ativos.forEach(ItemPca::enviadoAoPncp);
                    }));
            return planos;
        }
        String itens = base + "/" + pca.getAno() + "/" + pca.getPncpSequencial() + "/itens";
        List<ItemPca> novos = todos.stream().filter(i -> !i.isExcluido() && i.getPncpSituacao() == SituacaoPncpItem.NAO_ENVIADO).toList();
        if (!novos.isEmpty()) {
            planos.add(new Plano("Incluir " + novos.size() + " item(ns) no PCA publicado", "POST", itens,
                    novos.stream().map(this::itemPcaJson).toList(), null, null, r -> novos.forEach(ItemPca::enviadoAoPncp)));
        }
        for (ItemPca i : todos) {
            if (!i.isExcluido() && i.getPncpSituacao() == SituacaoPncpItem.ALTERADO) {
                Map<String, Object> corpo = itemPcaJson(i);
                corpo.put("justificativa", i.getJustificativaAlteracao());
                planos.add(new Plano("Retificar o item " + i.getNumeroItem(), "PATCH", itens + "/" + i.getNumeroItem(),
                        corpo, null, null, r -> i.enviadoAoPncp()));
            } else if (i.isExcluido() && i.precisaEnviar()) {
                planos.add(new Plano("Excluir o item " + i.getNumeroItem(), "DELETE", itens + "/" + i.getNumeroItem(),
                        Map.of("justificativa", i.getJustificativaAlteracao()), null, null, r -> i.enviadoAoPncp()));
            }
        }
        return planos;
    }

    @Transactional(readOnly = true)
    public List<Operacao> previaPca(Long pcaId) {
        return previa(planoPca(planejamento.pca(pcaId)));
    }

    /** Publica ou retifica o PCA no PNCP; com tudo enviado, o PCA fica publicado e fechado para inclusões. */
    public Resultado enviarPca(Long pcaId) {
        Pca pca = planejamento.pca(pcaId);
        if (pca.getSituacao() == SituacaoPca.PUBLICADO) {
            throw new RegraNegocioException("O PCA " + pca.getAno() + " já está publicado no PNCP.");
        }
        Resultado r = executar(planoPca(pca), pcaId, null);
        if (r.sucesso()) {
            pca.fecharPublicado();
            return new Resultado(true, r.operacoes().isEmpty()
                    ? "O PNCP já estava em dia. PCA marcado como publicado e fechado para inclusões."
                    : r.mensagem() + " PCA publicado e fechado para inclusões.", r.operacoes());
        }
        return r;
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
            planos.add(new Plano("Publicar a contratação com o documento “" + principal.getTitulo() + "”", "POST", base,
                    compra, partes, cabecalhosDocumento(principal), r -> {
                        Matcher m = SEQ_COMPRA.matcher(local(r));
                        if (!m.find()) {
                            throw new RegraNegocioException("O PNCP aceitou, mas não devolveu o número da contratação: " + local(r));
                        }
                        p.publicadoNoPncp(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)));
                        principal.enviadoAoPncp(1);
                    }));
        } else if (p.isPncpPendente()) {
            Map<String, Object> corpo = compraJson(p, u, null);
            corpo.put("situacaoCompraId", p.getSituacao().codigoPncp());
            corpo.put("justificativa", p.getMotivoSituacao() != null ? corta(p.getMotivoSituacao(), 255)
                    : "Atualização dos dados da contratação pelo sistema de origem.");
            planos.add(new Plano("Retificar a contratação (dados e situação)", "PATCH", caminhoCompra(base, p),
                    corpo, null, null, r -> p.sincronizadoNoPncp()));
        }
        for (ArquivoProcesso a : pendentes) {
            planos.add(new Plano("Publicar o documento “" + a.getTitulo() + "”", "POST", "@compra/arquivos", null,
                    List.of(new Parte("arquivo", a.getNomeArquivo(), a.getTipoConteudo(), a.getConteudo())),
                    cabecalhosDocumento(a), r -> {
                        Matcher m = SEQ_ARQUIVO.matcher(local(r));
                        a.enviadoAoPncp(m.find() ? Integer.valueOf(m.group(1)) : null);
                    }));
        }
        Map<Long, Pessoa> fornecedores = contratos.fornecedores(itens.stream().map(ItemProcesso::getFornecedorId)
                .filter(Objects::nonNull).toList());
        for (ItemProcesso i : itens) {
            if (i.isPncpResultadoEnviado() || i.getSituacao() == SituacaoItem.EM_ANDAMENTO) {
                continue;
            }
            if (i.getSituacao() == SituacaoItem.HOMOLOGADO) {
                Pessoa f = fornecedores.get(i.getFornecedorId());
                planos.add(new Plano("Resultado do item " + i.getNumeroItem() + " (" + f.nome() + ")", "POST",
                        "@compra/itens/" + i.getNumeroItem() + "/resultados", resultadoJson(i, f, p.isSrp()), null, null,
                        r -> i.resultadoEnviado()));
            } else {
                Map<String, Object> corpo = new LinkedHashMap<>();
                corpo.put("situacaoCompraItemId", i.getSituacao().codigoPncp());
                corpo.put("justificativa", "Item " + i.getSituacao().name().toLowerCase() + " no processo "
                        + p.getProcessoAdministrativo() + ".");
                planos.add(new Plano("Situação do item " + i.getNumeroItem() + ": " + i.getSituacao().name().toLowerCase(),
                        "PATCH", "@compra/itens/" + i.getNumeroItem(), corpo, null, null, r -> i.resultadoEnviado()));
            }
        }
        return planos;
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

    public Resultado enviarContratacao(Long processoId) {
        ProcessoContratacao p = processos.processo(processoId);
        return executar(planoContratacao(p), null, p);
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

    private Resultado executar(List<Plano> planos, Long pcaId, ProcessoContratacao p) {
        if (!cliente.configurado()) {
            throw new RegraNegocioException("O usuário do PNCP não está configurado no servidor do GRP "
                    + "(GRP_PNCP_USUARIO e GRP_PNCP_SENHA). Confira a prévia do envio enquanto isso.");
        }
        if (planos.isEmpty()) {
            return new Resultado(true, "Nada pendente: o PNCP já está em dia.", List.of());
        }
        List<Operacao> feitas = new ArrayList<>();
        for (Plano pl : planos) {
            String endereco = endereco(pl, p, false);
            String conteudo = conteudo(pl);
            Resposta r;
            if (pl.partes() != null) {
                r = cliente.multipart(endereco, pl.partes(), pl.cabecalhos());
            } else {
                r = cliente.json(pl.metodo(), endereco, pl.corpo() == null ? null : json.writeValueAsString(pl.corpo()));
            }
            String resposta = r.corpo() == null || r.corpo().isBlank() ? r.location() : r.corpo();
            envios.save(new EnvioPncp(pl.descricao(), pcaId, p == null ? null : p.getId(), cliente.ambiente(),
                    pl.metodo(), cliente.enderecoBase() + endereco, conteudo, r.status(), resposta, r.sucesso()));
            feitas.add(new Operacao(pl.descricao(), pl.metodo(), endereco, conteudo, r.status(), resposta, r.sucesso()));
            if (!r.sucesso()) {
                return new Resultado(false, "O PNCP recusou: " + pl.descricao() + " (HTTP " + r.status() + "). "
                        + mensagemDoPncp(r.corpo()), feitas);
            }
            pl.aoConcluir().accept(r);
        }
        return new Resultado(true, "Enviado ao PNCP (" + feitas.size() + " operação(ões)).", feitas);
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

    private static Integer sequencial(Pattern padrao, Resposta r) {
        Matcher m = padrao.matcher(local(r));
        return m.find() ? Integer.valueOf(m.group(2)) : null;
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
                || processos.itens(p.getId()).stream().anyMatch(i -> i.getSituacao() != SituacaoItem.EM_ANDAMENTO
                && !i.isPncpResultadoEnviado());
    }
}
