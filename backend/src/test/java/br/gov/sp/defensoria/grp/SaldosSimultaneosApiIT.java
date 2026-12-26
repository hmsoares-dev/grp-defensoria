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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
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

    @BeforeEach
    void ordemDaDespesaSemExigencia() {
        OrdemDaDespesaSemExigencia.ligar(jdbc);
    }

    @AfterEach
    void voltarAOrdemDaDespesa() {
        OrdemDaDespesaSemExigencia.desligar(jdbc);
    }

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
    void reforcoAnulacaoEEstornoMudamOSaldoSemApagarOOriginal() throws Exception {
        Cenario c = cenario(2049, "4895", "90461005000104", 5000);
        long contrato = criar("/api/v1/contratos", """
                {"unidadeGestoraId":%d,"numero":9049,"ano":2026,"processoAdministrativo":"2026/0099049","situacao":"EM_EXECUCAO",
                 "objeto":"Vigilância","formaContratacao":"LICITACAO","modalidadeId":%d,"valorOriginal":3000,
                 "dataInicioVigencia":"2026-01-01","prazoVigencia":12,"unidadePrazo":"MESES","fornecedorIds":[%d]}
                """.formatted(c.ug, buscar("/api/v1/apoio-contratos", "MODALIDADE", "descricao", "Pregão Eletrônico"), c.fornecedor));
        long empenho = criar("/api/v1/contratos/" + contrato + "/empenhos", empenho(c, 9300, c.a, 1000));
        String urlEmpenho = "/api/v1/empenhos/" + empenho;
        String meses = "{\"data\":\"%s\",\"meses\":{\"2\":%d},\"motivo\":\"Ajuste\"}";
        String valor = "{\"data\":\"2049-03-10\",\"valor\":%d,\"motivo\":\"Pago em duplicidade\"}";

        // Reforços simultâneos: o contrato de R$ 3.000 só comporta um
        recusa(urlEmpenho + "/reforco", meses.formatted("2050-01-05", 100), "O reforço precisa ser do mesmo ano do empenho.");
        recusa(urlEmpenho + "/reforco", meses.formatted("2049-02-01", 100),
                "A data não pode ser anterior à do documento (10/02/2049).");
        assertThat(juntos(java.util.Collections.nCopies(AO_MESMO_TEMPO,
                pedido(urlEmpenho + "/reforco", meses.formatted("2049-02-15", 1500))))).containsOnlyOnce(201);
        assertThat(soma("SELECT valor FROM contratos.empenho WHERE id = ?", empenho)).isEqualByComparingTo("2500");

        long nota = criar(urlEmpenho + "/notas-lancamento",
                "{\"ano\":2049,\"numero\":\"9300\",\"data\":\"2049-02-20\",\"mesReferencia\":2,\"valor\":2500}");
        long programacao = criar("/api/v1/notas-lancamento/" + nota + "/programacoes-desembolso",
                "{\"ano\":2049,\"numero\":\"9300\",\"data\":\"2049-02-22\",\"valor\":2500}");
        long ateste = criar("/api/v1/contratos/" + contrato + "/atestes", """
                {"competencia":"2026-01-01","tipoDocumento":"FATURA","numeroDocumento":"F 9","valorDocumento":2500,
                 "pelaDirecao":true,"dataAteste":"2026-02-05","resultados":[],"descontosMulta":[]}
                """);
        enviar("/api/v1/atestes/" + ateste + "/atestado", "").andExpect(status().isOk());
        String corpoPagamento = """
                {"atesteId":%d,"tipoDocumento":"FATURA","numeroDocumento":"F 9","dataPagamento":"2049-02-25",
                 "valorDocumento":2500,"desconto":0}
                """.formatted(ateste);
        String urlPagamentos = "/api/v1/programacoes-desembolso/" + programacao + "/pagamentos";
        long pagamento = criar(urlPagamentos, corpoPagamento);

        // De trás para frente: só se devolve o que o passo seguinte não usa
        recusa(urlEmpenho + "/anulacao", meses.formatted("2049-03-10", 1), "No mês 2 há R$ 0,00 sem liquidação: não dá para "
                + "anular R$ 1,00. Para anular mais, estorne antes a nota de lançamento.");
        recusa("/api/v1/notas-lancamento/" + nota + "/estorno", valor.formatted(1), "Saldo da nota de lançamento sem programação "
                + "de desembolso: R$ 0,00. O valor de R$ 1,00 passa desse saldo. Para devolver mais, cancele antes a "
                + "programação de desembolso.");
        recusa("/api/v1/programacoes-desembolso/" + programacao + "/cancelamento", valor.formatted(1), "Saldo da programação de "
                + "desembolso sem pagamento: R$ 0,00. O valor de R$ 1,00 passa desse saldo. Para devolver mais, estorne "
                + "antes o pagamento.");
        recusa("/api/v1/pagamentos/" + pagamento + "/estorno", "{\"data\":\"2049-03-10\",\"motivo\":\"x\"}", "Informe o valor.");
        enviar("/api/v1/pagamentos/" + pagamento + "/estorno", "{\"data\":\"2049-03-10\",\"valor\":1}")
                .andExpect(status().isBadRequest());

        // Estornos simultâneos do mesmo pagamento: só um entra
        assertThat(juntos(java.util.Collections.nCopies(AO_MESMO_TEMPO,
                pedido("/api/v1/pagamentos/" + pagamento + "/estorno", valor.formatted(2500))))).containsOnlyOnce(201);
        assertThat(soma("SELECT valor_pago FROM contratos.pagamento WHERE id = ?", pagamento)).isEqualByComparingTo("0");

        // O pagamento estornado não muda mais nem é excluído, e o saldo dele pode ser pago de novo
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/v1/pagamentos/" + pagamento)
                        .with(administrador()).contentType(MediaType.APPLICATION_JSON).content(corpoPagamento))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/v1/pagamentos/" + pagamento)
                .with(administrador())).andExpect(status().isUnprocessableContent());
        long novo = criar(urlPagamentos, corpoPagamento);
        enviar("/api/v1/atestes/" + ateste + "/reabertura", "").andExpect(status().isUnprocessableContent());
        criar("/api/v1/pagamentos/" + novo + "/estorno", valor.formatted(2500));

        // Fatura com pagamento todo estornado reabre, mas não some
        enviar("/api/v1/atestes/" + ateste + "/reabertura", "").andExpect(status().isOk());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/api/v1/atestes/" + ateste)
                .with(administrador())).andExpect(status().isUnprocessableContent());

        criar("/api/v1/programacoes-desembolso/" + programacao + "/cancelamento", valor.formatted(2500));
        criar("/api/v1/notas-lancamento/" + nota + "/estorno", valor.formatted(500));
        recusa(urlEmpenho + "/anulacao", meses.formatted("2049-03-10", 501), "No mês 2 há R$ 500,00 sem liquidação: não dá para "
                + "anular R$ 501,00. Para anular mais, estorne antes a nota de lançamento.");
        criar("/api/v1/notas-lancamento/" + nota + "/estorno", valor.formatted(2000));
        criar(urlEmpenho + "/anulacao", meses.formatted("2049-03-10", 2500));

        mvc.perform(get("/api/v1/contratos/" + contrato + "/execucao").with(administrador()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resumo.empenhado").value(0))
                .andExpect(jsonPath("$.resumo.liquidado").value(0))
                .andExpect(jsonPath("$.resumo.pago").value(0))
                .andExpect(jsonPath("$.resumo.saldoAEmpenhar").value(3000))
                .andExpect(jsonPath("$.empenhos[0].dotacao.saldo").value(5000))
                .andExpect(jsonPath("$.empenhos[0].movimentos.length()").value(2))
                .andExpect(jsonPath("$.empenhos[0].movimentos[0].tipo").value("REFORCO"))
                .andExpect(jsonPath("$.empenhos[0].movimentos[0].meses.2").value(1500))
                .andExpect(jsonPath("$.empenhos[0].movimentos[1].tipo").value("ANULACAO"))
                .andExpect(jsonPath("$.empenhos[0].movimentos[1].registradoPor").value("admin.saldo"))
                .andExpect(jsonPath("$.notas[0].movimentos.length()").value(2))
                .andExpect(jsonPath("$.programacoes[0].movimentos[0].tipo").value("CANCELAMENTO"))
                .andExpect(jsonPath("$.pagamentos[0].movimentos[0].motivo").value("Pago em duplicidade"));

        // Na trilha de auditoria, com o documento e o motivo
        mvc.perform(get("/api/v1/auditoria/eventos").with(administrador()).param("tipo", "ESTORNO")
                        .param("tabela", "contratos.movimento_execucao").param("texto", "2049NE9300"))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.itens[0].moduloNome").value("Contratos"))
                .andExpect(jsonPath("$.itens[0].motivo").value("Ajuste"));
    }

    private void recusa(String url, String corpo, String mensagem) throws Exception {
        enviar(url, corpo).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.detail").value(mensagem));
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
        // Regra em Tabelas pode bloquear sempre, mesmo com justificativa
        RegraDeTeste.com(jdbc, "ORCAMENTO_TROCA_DE_FONTE", "BLOQUEIA", () ->
                enviar(url, "{\"justificativaFontes\":\"Autorizado pelo Decreto 80.001, art. 3º\"}")
                        .andExpect(status().isUnprocessableContent())
                        .andExpect(jsonPath("$.detail").value(allOf(startsWith("Esta alteração troca a fonte de recurso"),
                                containsString("Corrija os itens")))));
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
