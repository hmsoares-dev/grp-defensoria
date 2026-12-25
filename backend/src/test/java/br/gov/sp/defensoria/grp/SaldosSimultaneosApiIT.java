package br.gov.sp.defensoria.grp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Várias pessoas gastando o mesmo saldo no mesmo instante, e a fonte de recurso nas alterações do orçamento. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ClassificacaoApiIT.Banco.class)
class SaldosSimultaneosApiIT {

    private static final int AO_MESMO_TEMPO = 6;

    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcTemplate jdbc;

    static RequestPostProcessor administrador() {
        return jwt().jwt(j -> j.subject("admin.saldo")).authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR"));
    }

    private ResultActions enviar(String url, String corpo) throws Exception {
        return mvc.perform(post(url).with(administrador()).contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    private long criar(String url, String corpo) throws Exception {
        String json = enviar(url, corpo).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Integer) JsonPath.read(json, "$.id")).longValue();
    }

    private long buscar(String url, String tipo, String campo, String valor) throws Exception {
        String json = mvc.perform(get(url).param("tipo", tipo).with(administrador())).andReturn().getResponse().getContentAsString();
        List<Integer> ids = JsonPath.read(json, "$[?(@." + campo + " == '" + valor + "')].id");
        return ids.getFirst();
    }

    /** Dispara todos juntos e devolve o status de cada resposta. */
    private List<Integer> juntos(List<Callable<Integer>> pedidos) throws Exception {
        var largada = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(pedidos.size())) {
            List<Future<Integer>> respostas = new ArrayList<>();
            for (Callable<Integer> p : pedidos) {
                respostas.add(executor.submit(() -> {
                    largada.await();
                    return p.call();
                }));
            }
            largada.countDown();
            List<Integer> status = new ArrayList<>();
            for (Future<Integer> r : respostas) {
                status.add(r.get());
            }
            return status;
        }
    }

    private Callable<Integer> pedido(String url, String corpo) {
        return () -> enviar(url, corpo).andReturn().getResponse().getStatus();
    }

    /** LOA publicada com duas dotações na fonte do Tesouro e uma em outra fonte, mais fornecedor e classificação. */
    private record Cenario(int ano, long ug, long a, long b, long outraFonte, long fornecedor, long classificacao) {
    }

    private Cenario cenario(int ano, String codigo, String cnpj, int valor) throws Exception {
        long ug = buscar("/api/v1/unidades-gestoras", "", "codigo", "420101");
        long tesouro = buscar("/api/v1/fontes-recurso", "", "codigo", "001.001.001");
        long outra = criar("/api/v1/fontes-recurso", "{\"codigo\":\"09" + codigo.charAt(3) + ".009.009\",\"descricao\":\"Fundo de teste\"}");
        long funcao = buscar("/api/v1/classificacoes-despesa", "FUNCAO", "codigo", "04");
        long subfuncao = buscar("/api/v1/classificacoes-despesa", "SUBFUNCAO", "codigo", "122");
        long programa = criar("/api/v1/classificacoes-despesa", "{\"tipo\":\"PROGRAMA\",\"codigo\":\"" + codigo + "\",\"descricao\":\"Programa S\"}");
        long acao = criar("/api/v1/classificacoes-despesa", "{\"tipo\":\"ACAO\",\"codigo\":\"" + codigo + "\",\"descricao\":\"Ação S\"}");
        long material = buscar("/api/v1/classificacoes-despesa", "NATUREZA", "codigo", "3.3.90.30");
        long servico = buscar("/api/v1/classificacoes-despesa", "NATUREZA", "codigo", "3.3.90.39");
        criar("/api/v1/loas", "{\"exercicio\":%d,\"numeroLei\":\"19.%s\",\"dataLei\":\"%d-12-20\",\"dataPublicacao\":\"%d-12-21\"}"
                .formatted(ano, codigo.substring(1), ano - 1, ano - 1));
        String dotacao = """
                {"unidadeGestoraId":%d,"funcaoId":%d,"subfuncaoId":%d,"programaId":%d,"acaoId":%d,
                 "naturezaId":%d,"fonteId":%d,"valor":%d}
                """;
        String url = "/api/v1/loas/" + ano + "/dotacoes";
        long a = criar(url, dotacao.formatted(ug, funcao, subfuncao, programa, acao, material, tesouro, valor));
        long b = criar(url, dotacao.formatted(ug, funcao, subfuncao, programa, acao, servico, tesouro, valor));
        long c = criar(url, dotacao.formatted(ug, funcao, subfuncao, programa, acao, material, outra, valor));
        enviar("/api/v1/loas/" + ano + "/publicacao", "{}").andExpect(status().isOk());
        long fornecedor = criar("/api/v1/fornecedores",
                "{\"tipoPessoa\":\"JURIDICA\",\"documento\":\"" + cnpj + "\",\"nome\":\"Fornecedor S " + codigo + "\"}");
        return new Cenario(ano, ug, a, b, c, fornecedor,
                buscar("/api/v1/apoio-contratos", "CLASSIFICACAO", "descricao", "Materiais de consumo em geral"));
    }

    private long despesa(Cenario c, int numero) throws Exception {
        return criar("/api/v1/despesas-sem-contrato", """
                {"unidadeGestoraId":%d,"processoAdministrativo":"%010d/%d","situacao":"EM_EXECUCAO",
                 "objeto":"Papel","classificacaoId":%d,"fornecedorIds":[%d]}
                """.formatted(c.ug, numero, c.ano, c.classificacao, c.fornecedor));
    }

    private String empenho(Cenario c, int numero, long dotacao, int valor) {
        return """
                {"unidadeGestoraId":%d,"ano":%d,"numero":"%d","dataEmissao":"%d-02-10","dotacaoId":%d,
                 "fornecedorId":%d,"meses":{"2":%d}}
                """.formatted(c.ug, c.ano, numero, c.ano, dotacao, c.fornecedor, valor);
    }

    private long alteracao(Cenario c, long reduzida, long acrescida, int valor) throws Exception {
        long id = criar("/api/v1/loas/" + c.ano + "/alteracoes",
                "{\"tipo\":\"REMANEJAMENTO\",\"tipoAto\":\"Decreto\",\"numeroAto\":\"80.001\",\"dataAto\":\"%d-03-10\"}".formatted(c.ano));
        String itens = "/api/v1/alteracoes-orcamentarias/" + id + "/itens";
        enviar(itens, "{\"operacao\":\"REDUCAO\",\"dotacaoId\":%d,\"valor\":%d}".formatted(reduzida, valor)).andExpect(status().isCreated());
        enviar(itens, "{\"operacao\":\"ACRESCIMO\",\"dotacaoId\":%d,\"valor\":%d}".formatted(acrescida, valor)).andExpect(status().isCreated());
        return id;
    }

    private BigDecimal soma(String sql, Object... args) {
        return jdbc.queryForObject(sql, BigDecimal.class, args);
    }

    @Test
    void doisGastosAoMesmoTempoNaoPassamDoSaldo() throws Exception {
        Cenario c = cenario(2046, "4861", "90461001000126", 1100);

        // Empenhos de despesas diferentes na mesma dotação de R$ 1.100
        List<Callable<Integer>> empenhos = new ArrayList<>();
        for (int i = 0; i < AO_MESMO_TEMPO; i++) {
            empenhos.add(pedido("/api/v1/despesas-sem-contrato/" + despesa(c, 9100 + i) + "/empenhos",
                    empenho(c, 9100 + i, c.a, 1000)));
        }
        assertThat(juntos(empenhos)).containsOnlyOnce(201).filteredOn(s -> s != 201).containsOnly(422);
        assertThat(soma("SELECT SUM(valor) FROM contratos.empenho WHERE dotacao_id = ?", c.a)).isEqualByComparingTo("1000");

        // Um empenho e uma redução disputando o saldo da dotação B: só um dos dois cabe
        long remanejamento = alteracao(c, c.b, c.a, 1000);
        List<Integer> disputa = juntos(List.of(
                pedido("/api/v1/alteracoes-orcamentarias/" + remanejamento + "/efetivacao", "{}"),
                pedido("/api/v1/despesas-sem-contrato/" + despesa(c, 9110) + "/empenhos", empenho(c, 9110, c.b, 1000))));
        assertThat(disputa).containsOnlyOnce(422).filteredOn(s -> s != 422).hasSize(1).allMatch(s -> s == 200 || s == 201);

        // Notas, programações e pagamentos do mesmo empenho
        long despesa = despesa(c, 9120);
        long empenho = criar("/api/v1/despesas-sem-contrato/" + despesa + "/empenhos", empenho(c, 9120, c.outraFonte, 500));
        List<Callable<Integer>> notas = new ArrayList<>();
        for (int i = 0; i < AO_MESMO_TEMPO; i++) {
            notas.add(pedido("/api/v1/empenhos/" + empenho + "/notas-lancamento",
                    "{\"ano\":2046,\"numero\":\"%d\",\"data\":\"2046-02-20\",\"mesReferencia\":2,\"valor\":500}".formatted(9100 + i)));
        }
        assertThat(juntos(notas)).containsOnlyOnce(201);
        long nota = soma("SELECT id FROM contratos.nota_lancamento WHERE empenho_id = ?", empenho).longValue();
        List<Callable<Integer>> programacoes = new ArrayList<>();
        for (int i = 0; i < AO_MESMO_TEMPO; i++) {
            programacoes.add(pedido("/api/v1/notas-lancamento/" + nota + "/programacoes-desembolso",
                    "{\"ano\":2046,\"numero\":\"%d\",\"data\":\"2046-02-22\",\"valor\":500}".formatted(9100 + i)));
        }
        assertThat(juntos(programacoes)).containsOnlyOnce(201);
        long programacao = soma("SELECT id FROM contratos.programacao_desembolso WHERE nota_lancamento_id = ?", nota).longValue();
        List<Callable<Integer>> pagamentos = new ArrayList<>();
        for (int i = 0; i < AO_MESMO_TEMPO; i++) {
            // Uma fatura para cada pagamento: aqui só a programação limita
            String atestes = "/api/v1/despesas-sem-contrato/" + despesa + "/atestes";
            long ateste = criar(atestes, """
                    {"competencia":"2026-02-01","tipoDocumento":"NOTA_FISCAL","numeroDocumento":"NF %d","valorDocumento":500,
                     "atestante":"Ana Lima, Diretora","dataAteste":"2026-02-20"}
                    """.formatted(i));
            enviar(atestes + "/" + ateste + "/atestado", "").andExpect(status().isOk());
            pagamentos.add(pedido("/api/v1/programacoes-desembolso/" + programacao + "/pagamentos", """
                    {"atesteId":%d,"tipoDocumento":"NOTA_FISCAL","numeroDocumento":"NF %d",
                     "dataPagamento":"2046-02-25","valorDocumento":500,"desconto":0}
                    """.formatted(ateste, i)));
        }
        assertThat(juntos(pagamentos)).containsOnlyOnce(201);
    }

    @Test
    void pagamentosDaMesmaFaturaNaoPassamDoAteste() throws Exception {
        Cenario c = cenario(2048, "4883", "90461004000160", 5000);
        long contrato = criar("/api/v1/contratos", """
                {"unidadeGestoraId":%d,"numero":9048,"ano":2026,"processoAdministrativo":"2026/0099048","situacao":"EM_EXECUCAO",
                 "objeto":"Limpeza","formaContratacao":"LICITACAO","modalidadeId":%d,"valorOriginal":5000,
                 "dataInicioVigencia":"2026-01-01","prazoVigencia":12,"unidadePrazo":"MESES","fornecedorIds":[%d]}
                """.formatted(c.ug, buscar("/api/v1/apoio-contratos", "MODALIDADE", "descricao", "Pregão Eletrônico"), c.fornecedor));
        long empenho = criar("/api/v1/contratos/" + contrato + "/empenhos", empenho(c, 9200, c.a, 3000));
        long ateste = criar("/api/v1/contratos/" + contrato + "/atestes", """
                {"competencia":"2026-01-01","tipoDocumento":"FATURA","numeroDocumento":"F 1","valorDocumento":500,
                 "pelaDirecao":true,"dataAteste":"2026-02-05","resultados":[],"descontosMulta":[]}
                """);
        enviar("/api/v1/atestes/" + ateste + "/atestado", "").andExpect(status().isOk());
        // Cada pagamento sai de uma programação diferente, todas com saldo: só a fatura limita
        List<Callable<Integer>> pagamentos = new ArrayList<>();
        for (int i = 0; i < AO_MESMO_TEMPO; i++) {
            long nota = criar("/api/v1/empenhos/" + empenho + "/notas-lancamento",
                    "{\"ano\":2048,\"numero\":\"%d\",\"data\":\"2048-02-20\",\"mesReferencia\":2,\"valor\":500}".formatted(9200 + i));
            long programacao = criar("/api/v1/notas-lancamento/" + nota + "/programacoes-desembolso",
                    "{\"ano\":2048,\"numero\":\"%d\",\"data\":\"2048-02-22\",\"valor\":500}".formatted(9200 + i));
            pagamentos.add(pedido("/api/v1/programacoes-desembolso/" + programacao + "/pagamentos", """
                    {"atesteId":%d,"tipoDocumento":"FATURA","numeroDocumento":"F 1","dataPagamento":"2048-02-25",
                     "valorDocumento":500,"desconto":0}
                    """.formatted(ateste)));
        }
        assertThat(juntos(pagamentos)).containsOnlyOnce(201).filteredOn(s -> s != 201).containsOnly(422);
        assertThat(soma("SELECT SUM(valor_pago) FROM contratos.pagamento WHERE ateste_id = ?", ateste)).isEqualByComparingTo("500");
    }

    @Test
    void pedidosDaMesmaAtaNaoPassamDaQuantidadeRegistrada() throws Exception {
        long ug = buscar("/api/v1/unidades-gestoras", "", "codigo", "420101");
        long fornecedor = criar("/api/v1/fornecedores",
                "{\"tipoPessoa\":\"JURIDICA\",\"documento\":\"90461002000170\",\"nome\":\"Fornecedor da ARP simultânea\"}");
        LocalDate hoje = LocalDate.now();
        long ata = criar("/api/v1/atas", """
                {"unidadeGestoraId":%d,"numero":9046,"ano":2026,"processoAdministrativo":"2026/0099046",
                 "tipo":"FORNECIMENTO","situacao":"EM_EXECUCAO","objeto":"Cadeiras","formaContratacao":"LICITACAO",
                 "modalidadeId":%d,"numeroLicitacao":"9046/2026","dataInicioVigencia":"%s","prazoVigencia":12,
                 "unidadePrazo":"MESES","fornecedorIds":[%d]}
                """.formatted(ug, buscar("/api/v1/apoio-contratos", "MODALIDADE", "descricao", "Pregão Eletrônico"),
                hoje.minusDays(5), fornecedor));
        long item = criar("/api/v1/atas/" + ata + "/itens", """
                {"fornecedorId":%d,"codigoSiafisico":"9046","descricao":"CADEIRA","especificacao":"Giratória",
                 "unidadeFornecimentoId":%d,"marca":"X",
                 "quantidade":10,"valorUnitario":5}
                """.formatted(fornecedor, buscar("/api/v1/apoio-contratos", "UNIDADE_FORNECIMENTO", "descricao", "UNIDADE")));
        String corpo = "{\"dataPedido\":\"%s\",\"itens\":[{\"itemId\":%d,\"quantidade\":7}]}".formatted(hoje, item);
        List<Callable<Integer>> pedidos = new ArrayList<>();
        for (int i = 0; i < AO_MESMO_TEMPO; i++) {
            pedidos.add(pedido("/api/v1/atas/" + ata + "/pedidos", corpo));
        }
        assertThat(juntos(pedidos)).containsOnlyOnce(201).filteredOn(s -> s != 201).containsOnly(422);
    }

    @Test
    void remanejamentoEntreFontesPedeJustificativa() throws Exception {
        Cenario c = cenario(2047, "4872", "90461003000115", 1000);
        String mesmaFonte = "/api/v1/alteracoes-orcamentarias/" + alteracao(c, c.a, c.b, 100) + "/efetivacao";
        enviar(mesmaFonte, "{}").andExpect(status().isOk()).andExpect(jsonPath("$.justificativaFontes").value(nullValue()));

        long id = alteracao(c, c.outraFonte, c.a, 300);
        String url = "/api/v1/alteracoes-orcamentarias/" + id + "/efetivacao";
        enviar(url, "{}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.confirmar").value(true))
                .andExpect(jsonPath("$.detail").value(allOf(startsWith("Esta alteração troca a fonte de recurso"),
                        containsString("a fonte 092.009.009 perde"), containsString("a fonte 001.001.001 ganha"))));
        enviar(url, "{\"justificativaFontes\":\"  ok \"}").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(startsWith("Explique por que a fonte")));
        mvc.perform(get("/api/v1/alteracoes-orcamentarias/{id}", id).with(administrador()))
                .andExpect(jsonPath("$.situacao").value("RASCUNHO"));
        enviar(url, "{\"justificativaFontes\":\"Autorizado pelo Decreto 80.001, art. 3º\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("EFETIVADA"))
                .andExpect(jsonPath("$.justificativaFontes").value("Autorizado pelo Decreto 80.001, art. 3º"));
    }
}
