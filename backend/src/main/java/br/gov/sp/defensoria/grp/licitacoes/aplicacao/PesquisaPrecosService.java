package br.gov.sp.defensoria.grp.licitacoes.aplicacao;

import br.gov.sp.defensoria.grp.comum.Documento;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegrasDoSistema;
import br.gov.sp.defensoria.grp.licitacoes.aplicacao.ProcessosService.LimitesPesquisa;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Cotacao;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.FonteCotacao;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.TipoItem;
import br.gov.sp.defensoria.grp.licitacoes.dominio.ItemProcesso;
import br.gov.sp.defensoria.grp.licitacoes.dominio.ProcessoContratacao;
import br.gov.sp.defensoria.grp.licitacoes.pncp.ClienteCompras;
import br.gov.sp.defensoria.grp.licitacoes.pncp.ClientePncp.Resposta;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Procura, nos dados abertos do Compras.gov.br, os preços já pagos por outros órgãos pelo mesmo item do catálogo. Só
 * mostra: quem escolhe os que entram na pesquisa do item é a pessoa.
 */
@Service
public class PesquisaPrecosService {

    /** Material: pelo código do item (CATMAT) ou por todos os do mesmo PDM. Serviço: só pelo código (CATSER). */
    public enum Por {
        ITEM, PDM
    }

    /**
     * Um preço encontrado, com os textos prontos para virar cotação.
     *
     * @param unidade unidade de fornecimento, como "CAIXA 500 FL"
     * @param incluido se já está na pesquisa do item
     */
    public record Preco(LocalDate data, String orgao, String municipio, String uf, String fornecedor, String documento,
                        String descricao, String marca, BigDecimal quantidade, String unidade, BigDecimal valorUnitario,
                        String origem, String referencia, boolean incluido) {
    }

    /**
     * @param desde começo do período procurado, pela validade do painel de preços
     * @param total quantos preços o Compras.gov.br tem com esses filtros; pode ser mais do que os mostrados
     * @param brasil se a procura foi no país todo
     * @param podeAmpliar se a regra deixa procurar no país todo
     */
    public record Resultado(List<Preco> precos, int total, LocalDate desde, boolean brasil, boolean podeAmpliar) {
    }

    private record Contexto(TipoItem tipo, LocalDate desde, LocalDate ate, int minimo, int maximo, String abrangencia,
                            Set<String> referencias) {
    }

    private record Busca(List<Preco> precos, int total) {
    }

    private static final int POR_PAGINA = 500;
    /** Além disso a tela demoraria demais; o total encontrado sempre aparece. */
    private static final int MAX_PAGINAS = 4;

    private final ProcessosService processos;
    private final RegrasDoSistema regras;
    private final ClienteCompras cliente;
    private final TransactionTemplate leitura;
    private final JsonMapper json;

    PesquisaPrecosService(ProcessosService processos, RegrasDoSistema regras, ClienteCompras cliente,
                          PlatformTransactionManager transacoes, JsonMapper json) {
        this.processos = processos;
        this.regras = regras;
        this.cliente = cliente;
        this.leitura = new TransactionTemplate(transacoes);
        this.leitura.setReadOnly(true);
        this.json = json;
    }

    @Transactional(propagation = Propagation.NEVER)
    public Resultado procurar(Long processoId, Long itemId, Por por, String codigoInformado, boolean brasil) {
        String codigo = codigoInformado.strip();
        if (!codigo.matches("\\d{1,10}")) {
            throw new RegraNegocioException("O código do catálogo tem só números.");
        }
        Contexto c = leitura.execute(tx -> contexto(processoId, itemId));
        if (c.tipo() == TipoItem.SERVICO && por == Por.PDM) {
            throw new RegraNegocioException("O PDM é só de materiais. Para serviço, informe o código do CATSER.");
        }
        boolean podeAmpliar = !RegraSistema.SP.equals(c.abrangencia());
        boolean noBrasil = RegraSistema.BRASIL.equals(c.abrangencia()) || brasil && podeAmpliar;
        Busca b = buscar(c, por, codigo, noBrasil);
        if (!noBrasil && podeAmpliar && b.precos().size() < c.minimo()) {
            noBrasil = true;
            b = buscar(c, por, codigo, true);
        }
        return new Resultado(b.precos(), b.total(), c.desde(), noBrasil, podeAmpliar);
    }

    private Contexto contexto(Long processoId, Long itemId) {
        ProcessoContratacao p = processos.processo(processoId);
        ItemProcesso i = processos.item(processoId, itemId);
        LimitesPesquisa limites = processos.limitesPesquisa(p);
        LocalDate dia = limites.referencia();
        return new Contexto(i.getTipo(), dia.minusMonths(limites.validadeEmMeses().get(FonteCotacao.PAINEL_PRECOS)), dia,
                limites.minimoPrecos(), regras.inteiro(RegraSistema.LICITACAO_PRECOS_MAXIMO, dia),
                regras.valor(RegraSistema.LICITACAO_PRECOS_ABRANGENCIA, dia),
                i.getCotacoes().stream().map(Cotacao::getReferencia).collect(Collectors.toSet()));
    }

    private Busca buscar(Contexto c, Por por, String codigo, boolean brasil) {
        String filtro = (c.tipo() == TipoItem.SERVICO ? "/modulo-pesquisa-preco/3_consultarServico?codigoItemCatalogo=" + codigo
                : "/modulo-pesquisa-preco/1_consultarMaterial?tipo=" + (por == Por.PDM ? "codigoPdm" : "codigoItemCatalogo")
                        + "&codigo=" + codigo)
                + "&dataCompraInicio=" + c.desde() + "&dataCompraFim=" + c.ate() + (brasil ? "" : "&estado=SP")
                + "&tamanhoPagina=" + POR_PAGINA + "&pagina=";
        List<Preco> precos = new ArrayList<>();
        int total = 0;
        for (int pagina = 1; pagina <= MAX_PAGINAS; pagina++) {
            JsonNode raiz = ler(filtro + pagina);
            total = Math.max(total, raiz.path("totalRegistros").asInt(0));
            for (JsonNode n : raiz.path("resultado")) {
                Preco p = preco(n, c);
                if (p != null) {
                    precos.add(p);
                }
            }
            // o site devolve primeiro as compras recentes, sem ordem exata: uma página cheia basta
            if (raiz.path("paginasRestantes").asInt(0) <= 0 || precos.size() >= c.maximo()) {
                break;
            }
        }
        precos.sort(Comparator.comparing(Preco::data).reversed());
        return new Busca(precos.stream().limit(c.maximo()).toList(), Math.max(total, precos.size()));
    }

    private JsonNode ler(String caminho) {
        Resposta r = cliente.consultar(caminho);
        if (!r.sucesso()) {
            throw new RegraNegocioException("O Compras.gov.br não respondeu à busca de preços (HTTP " + r.status()
                    + "). Tente de novo mais tarde ou inclua os preços à mão.");
        }
        try {
            return json.readTree(r.corpo());
        } catch (JacksonException e) {
            throw new RegraNegocioException("O Compras.gov.br respondeu fora do formato esperado. Tente de novo mais tarde.");
        }
    }

    /** Nulo quando falta o essencial: a data, o valor ou a compra de onde veio. */
    private static Preco preco(JsonNode n, Contexto c) {
        LocalDate data = data(texto(n, "dataResultado"));
        if (data == null || data.isAfter(c.ate())) {
            data = data(texto(n, "dataCompra"));
        }
        BigDecimal valor = numero(n, "precoUnitario");
        String compra = texto(n, "idCompra");
        // o mesmo item da mesma compra pode ter mais de um fornecedor; o registro é único
        String registro = texto(n, "idItemCompra");
        if (data == null || data.isAfter(c.ate()) || valor == null || compra == null || registro == null) {
            return null;
        }
        String orgao = primeiro(texto(n, "nomeUasg"), texto(n, "nomeOrgao"), "Órgão não informado");
        String uf = texto(n, "estado");
        String fornecedor = texto(n, "nomeFornecedor");
        String ni = Documento.somenteAlfanumericos(texto(n, "niFornecedor"));
        String unidade = unidade(n);
        String marca = texto(n, "marca");
        String referencia = "Compras.gov.br, compra " + compra + ", item " + texto(n, "numeroItemCompra") + ", registro " + registro;
        return new Preco(data, orgao, texto(n, "municipio"), uf, fornecedor,
                Documento.cnpjValido(ni) || Documento.cpfValido(ni) ? ni : null,
                primeiro(texto(n, "descricaoDetalhadaItem"), texto(n, "descricaoItem")), marca, numero(n, "quantidade"), unidade, valor,
                corta(orgao + (uf == null ? "" : " (" + uf + ")") + (fornecedor == null ? "" : ", fornecedor " + fornecedor), 300),
                corta(referencia + (unidade == null ? "" : ", unidade " + unidade) + (marca == null ? "" : ", marca " + marca), 512),
                c.referencias().stream().anyMatch(r -> r != null && (r + ",").startsWith(referencia + ",")));
    }

    /** Material: "CAIXA 500 FL". Serviço: a unidade de medida. */
    private static String unidade(JsonNode n) {
        String nome = primeiro(texto(n, "nomeUnidadeFornecimento"), texto(n, "siglaUnidadeFornecimento"));
        String medida = texto(n, "siglaUnidadeMedida");
        if (nome == null) {
            return primeiro(texto(n, "nomeUnidadeMedida"), medida);
        }
        BigDecimal capacidade = numero(n, "capacidadeUnidadeFornecimento");
        return capacidade == null ? nome
                : nome + " " + capacidade.stripTrailingZeros().toPlainString().replace('.', ',') + (medida == null ? "" : " " + medida);
    }

    private static String texto(JsonNode n, String campo) {
        String s = n.path(campo).asString("").replaceAll("\\s+", " ").strip();
        return s.isEmpty() ? null : s;
    }

    private static String primeiro(String... opcoes) {
        return Stream.of(opcoes).filter(o -> o != null).findFirst().orElse(null);
    }

    /** Só valores maiores que zero, com até 4 casas, como a cotação guarda. */
    private static BigDecimal numero(JsonNode n, String campo) {
        JsonNode v = n.path(campo);
        if (!v.isNumber()) {
            return null;
        }
        BigDecimal d = v.decimalValue().setScale(4, java.math.RoundingMode.HALF_UP);
        return d.signum() > 0 ? d : null;
    }

    private static LocalDate data(String s) {
        try {
            return s == null || s.length() < 10 ? null : LocalDate.parse(s.substring(0, 10));
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static String corta(String s, int maximo) {
        return s.length() > maximo ? s.substring(0, maximo - 1) + "…" : s;
    }
}
