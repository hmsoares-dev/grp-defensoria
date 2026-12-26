package br.gov.sp.defensoria.grp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Administrador Geral: passa por cima das travas só com justificativa, e cada liberação fica na Auditoria. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ClassificacaoApiIT.Banco.class)
class AdministradorGeralApiIT {

    private static final String LOGIN = "geral.teste";
    private static final String MOTIVO = "Correção autorizada: ofício nº 12, ação urgente";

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

    @BeforeEach
    void cadastrarAdministradorGeral() {
        jdbc.update("INSERT INTO comum.usuario (login, nome) VALUES (?, 'Geral Teste') ON CONFLICT DO NOTHING", LOGIN);
        jdbc.update("""
                INSERT INTO comum.usuario_perfil (usuario_id, perfil_id)
                SELECT u.id, p.id FROM comum.usuario u, comum.perfil p WHERE u.login = ? AND p.administrador_geral
                ON CONFLICT DO NOTHING""", LOGIN);
    }

    static RequestPostProcessor geral() {
        return jwt().jwt(j -> j.subject(LOGIN));
    }

    static RequestPostProcessor administrador() {
        return jwt().jwt(j -> j.subject("admin.comum")).authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR"));
    }

    private ResultActions enviar(MockHttpServletRequestBuilder r, RequestPostProcessor quem, String corpo) throws Exception {
        return mvc.perform(r.with(quem).contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    private static long id(ResultActions r) throws Exception {
        return ((Number) JsonPath.read(r.andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }

    private long criar(String url, String corpo) throws Exception {
        return id(enviar(post(url), administrador(), corpo).andExpect(status().isCreated()));
    }

    private static MockHttpServletRequestBuilder liberado(MockHttpServletRequestBuilder r, String... travas) {
        return r.header("X-GRP-Liberar", String.join(",", travas)).header("X-GRP-Justificativa",
                URLEncoder.encode(MOTIVO, StandardCharsets.UTF_8).replace("+", "%20"));
    }

    interface Pedido {
        MockHttpServletRequestBuilder novo();
    }

    /**
     * O Administrador comum é recusado; o Administrador Geral é avisado e nada muda; com a justificativa, passa e a
     * liberação fica na trilha.
     */
    private ResultActions soComJustificativa(Pedido p, String corpo, String trava, String consequencia) throws Exception {
        enviar(p.novo(), administrador(), corpo).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.liberar").doesNotExist());
        enviar(p.novo(), geral(), corpo).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.liberar").value(trava))
                .andExpect(jsonPath("$.regra").isNotEmpty())
                .andExpect(jsonPath("$.detail").value(containsString(consequencia)));
        // sem justificativa o cabeçalho não vale; e quem não é geral não ganha nada mandando os cabeçalhos
        enviar(p.novo().header("X-GRP-Liberar", trava), geral(), corpo).andExpect(jsonPath("$.liberar").value(trava));
        enviar(liberado(p.novo(), trava), administrador(), corpo).andExpect(status().isUnprocessableContent());
        long antes = liberacoes();
        ResultActions r = enviar(liberado(p.novo(), trava), geral(), corpo).andExpect(status().is2xxSuccessful());
        assertThat(liberacoes()).isGreaterThan(antes);
        assertThat(jdbc.queryForObject("""
                SELECT motivo FROM comum.evento_auditoria WHERE tipo = 'LIBERACAO' ORDER BY id DESC LIMIT 1""", String.class))
                .isEqualTo(MOTIVO);
        return r;
    }

    private long liberacoes() {
        return jdbc.queryForObject("SELECT count(*) FROM comum.evento_auditoria WHERE tipo = 'LIBERACAO' AND usuario = ?",
                Long.class, LOGIN);
    }

    private long buscar(String url, String tipo, String campo, String valor) throws Exception {
        String json = mvc.perform(get(url).param("tipo", tipo).with(administrador())).andReturn().getResponse().getContentAsString();
        List<Integer> ids = JsonPath.read(json, "$[?(@." + campo + " == '" + valor + "')].id");
        return ids.getFirst();
    }

    private long classificacao(String tipo, String codigo) throws Exception {
        return buscar("/api/v1/classificacoes-despesa", tipo, "codigo", codigo);
    }

    // ---------- dados de preparo ----------

    private long ug;
    private long fornecedor;
    private long dotacao;
    private String modeloDotacao;

    private void prepararLoa(int ano, String valor) throws Exception {
        ug = buscar("/api/v1/unidades-gestoras", "", "codigo", "420101");
        criar("/api/v1/loas", "{\"exercicio\":%d,\"numeroLei\":\"1\",\"dataLei\":\"%d-12-20\",\"dataPublicacao\":\"%d-12-21\"}"
                .formatted(ano, ano - 1, ano - 1));
        long programa = criar("/api/v1/classificacoes-despesa",
                "{\"tipo\":\"PROGRAMA\",\"codigo\":\"6%s\",\"descricao\":\"Programa G\"}".formatted(ano - 1900));
        long acao = criar("/api/v1/classificacoes-despesa",
                "{\"tipo\":\"ACAO\",\"codigo\":\"6%s\",\"descricao\":\"Ação G\"}".formatted(ano - 1900));
        modeloDotacao = """
                {"unidadeGestoraId":%d,"funcaoId":%d,"subfuncaoId":%d,"programaId":%d,"acaoId":%d,"naturezaId":%%d,"fonteId":%d,"valor":%%s}
                """.formatted(ug, classificacao("FUNCAO", "04"), classificacao("SUBFUNCAO", "122"), programa, acao,
                buscar("/api/v1/fontes-recurso", "", "codigo", "1.500.10"));
        dotacao = criar("/api/v1/loas/" + ano + "/dotacoes",
                modeloDotacao.formatted(classificacao("NATUREZA", "3.3.90.30"), valor));
    }

    private long contrato(int ano, String documento) throws Exception {
        fornecedor = criar("/api/v1/fornecedores",
                "{\"tipoPessoa\":\"JURIDICA\",\"documento\":\"%s\",\"nome\":\"Geral Ltda\"}".formatted(documento));
        return criar("/api/v1/contratos", """
                {"unidadeGestoraId":%d,"numero":1,"ano":%d,"processoAdministrativo":"%d/0000001","situacao":"EM_EXECUCAO",
                 "objeto":"Limpeza","formaContratacao":"LICITACAO","modalidadeId":%d,"valorOriginal":60000,
                 "dataInicioVigencia":"2026-01-01","prazoVigencia":12,"unidadePrazo":"MESES","fornecedorIds":[%d]}
                """.formatted(ug, ano, ano, buscar("/api/v1/apoio-contratos", "MODALIDADE", "descricao", "Pregão Eletrônico"), fornecedor));
    }

    private String empenho(int ano, String numero, String valor) {
        return """
                {"unidadeGestoraId":%d,"ano":%d,"numero":"%s","dataEmissao":"%d-01-10","dotacaoId":%d,"fornecedorId":%d,"meses":{"1":%s}}
                """.formatted(ug, ano, numero, ano, dotacao, fornecedor, valor);
    }

    // ---------- testes ----------

    @Test
    void perfilSuperRestritoSoOutroAdministradorGeralDaOuTira() throws Exception {
        // grupo do login não dá o perfil, nem com o nome dele
        mvc.perform(get("/api/v1/usuario-atual").with(jwt().jwt(j -> j.subject("esperto"))
                        .authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR_GERAL"), new SimpleGrantedAuthority("ROLE_ADMINISTRADOR"))))
                .andExpect(jsonPath("$.administradorGeral").value(false));
        mvc.perform(get("/api/v1/usuario-atual").with(geral())).andExpect(jsonPath("$.administradorGeral").value(true));

        String perfis = mvc.perform(get("/api/v1/perfis").with(administrador())).andReturn().getResponse().getContentAsString();
        List<Integer> ids = JsonPath.read(perfis, "$[?(@.administradorGeral == true)].id");
        assertThat(ids).hasSize(1);
        int perfil = ids.getFirst();
        int consulta = ((List<Integer>) JsonPath.read(perfis, "$[?(@.codigo == 'CONSULTA')].id")).getFirst();
        String usuario = "{\"login\":\"novo.geral\",\"nome\":\"Novo\",\"ativo\":true,\"perfis\":[%d]}";
        enviar(post("/api/v1/usuarios"), administrador(), usuario.formatted(perfil)).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(containsString("Só um Administrador Geral")));
        long novo = id(enviar(post("/api/v1/usuarios"), geral(), usuario.formatted(perfil)).andExpect(status().isCreated()));
        enviar(put("/api/v1/usuarios/" + novo), administrador(), usuario.formatted(consulta)).andExpect(status().isUnprocessableContent());
        mvc.perform(delete("/api/v1/usuarios/" + novo).with(administrador())).andExpect(status().isUnprocessableContent());
        mvc.perform(delete("/api/v1/usuarios/" + novo).with(geral())).andExpect(status().isNoContent());

        // ninguém altera nem exclui o próprio perfil
        mvc.perform(delete("/api/v1/perfis/" + perfil).with(geral())).andExpect(status().isUnprocessableContent());
    }

    @Test
    void execucaoFinanceiraPagarSemAtesteMudarEExcluirEmpenho() throws Exception {
        int ano = 2057;
        prepararLoa(ano, "10000");
        long contrato = contrato(ano, "92004700000172");
        String empenhos = "/api/v1/contratos/" + contrato + "/empenhos";

        // acima do saldo da dotação (decisão de Henrique)
        long acima = id(soComJustificativa(() -> post(empenhos), empenho(ano, "1", "12000"), "SALDO_DOTACAO",
                "A dotação fica excedida em R$").andExpect(status().isCreated()));
        mvc.perform(get("/api/v1/contratos/" + contrato + "/execucao").with(administrador()))
                .andExpect(jsonPath("$.empenhos[0].dotacaoExcedida").value(true));
        // o valor do contrato não é trava: continua valendo para o Administrador Geral
        enviar(liberado(post(empenhos), "SALDO_DOTACAO"), geral(), empenho(ano, "2", "50000"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.liberar").doesNotExist());

        // nota, programação e pagamento sem ateste
        long nota = criar("/api/v1/empenhos/" + acima + "/notas-lancamento",
                "{\"ano\":2057,\"numero\":\"10\",\"data\":\"2057-01-20\",\"mesReferencia\":1,\"valor\":5000}");
        long pd = criar("/api/v1/notas-lancamento/" + nota + "/programacoes-desembolso",
                "{\"ano\":2057,\"numero\":\"20\",\"data\":\"2057-01-21\",\"valor\":5000}");
        String pagar = "/api/v1/programacoes-desembolso/" + pd + "/pagamentos";
        String pagamento = """
                {"tipoDocumento":"NOTA_FISCAL","numeroDocumento":"NF 9","dataPagamento":"2057-02-10","valorDocumento":%s}
                """;
        long pago = id(soComJustificativa(() -> post(pagar), pagamento.formatted("3000"), "PAGAMENTO_SEM_ATESTE", "não foi atestado"));
        mvc.perform(get("/api/v1/contratos/" + contrato + "/execucao").with(administrador()))
                .andExpect(jsonPath("$.pagamentos[0].atesteId").value(nullValue()));

        // quando a fatura é atestada, o pagamento se liga a ela: não dá para pagar a mesma fatura outra vez
        long ateste = criar("/api/v1/contratos/" + contrato + "/atestes", """
                {"competencia":"2026-01-01","tipoDocumento":"NOTA_FISCAL","numeroDocumento":"nf 9","valorDocumento":3000,
                 "pelaDirecao":true,"dataAteste":"2026-02-03","resultados":[],"descontosMulta":[]}
                """);
        mvc.perform(post("/api/v1/atestes/" + ateste + "/atestado").with(administrador())).andExpect(status().isOk());
        mvc.perform(get("/api/v1/contratos/" + contrato + "/execucao").with(administrador()))
                .andExpect(jsonPath("$.pagamentos[0].atesteId").value(ateste))
                .andExpect(jsonPath("$.faturas[0].saldo").value(0));
        enviar(liberado(post(pagar), "PAGAMENTO_SEM_ATESTE"), geral(), pagamento.formatted("10").replace("NF 9", "NF 9 "))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(containsString("já foi atestada")));

        // ateste pago: reabrir e excluir
        soComJustificativa(() -> post("/api/v1/atestes/" + ateste + "/reabertura"), "", "ATESTE_PAGO", "já tem pagamento");
        soComJustificativa(() -> delete("/api/v1/atestes/" + ateste), "", "ATESTE_PAGO", "pagamento sem ateste");
        mvc.perform(get("/api/v1/contratos/" + contrato + "/execucao").with(administrador()))
                .andExpect(jsonPath("$.pagamentos", hasSize(1)))
                .andExpect(jsonPath("$.pagamentos[0].atesteId").value(nullValue()));

        // documento com movimento: alterar
        criar("/api/v1/empenhos/" + acima + "/anulacao", "{\"data\":\"2057-01-25\",\"motivo\":\"x\",\"meses\":{\"1\":4000}}");
        soComJustificativa(() -> put("/api/v1/empenhos/" + acima), empenho(ano, "1-A", "7000"), "DOCUMENTO_COM_MOVIMENTO", "já tem reforço");
        mvc.perform(get("/api/v1/contratos/" + contrato + "/execucao").with(administrador()))
                .andExpect(jsonPath("$.empenhos[0].valor").value(7000))
                .andExpect(jsonPath("$.empenhos[0].movimentos", hasSize(1)));

        // excluir o empenho leva tudo o que depende dele, e a trilha guarda cada um com a justificativa
        soComJustificativa(() -> delete("/api/v1/empenhos/" + acima), "", "EXCLUSAO_EM_CADEIA",
                "1 nota de lançamento, 1 programação de desembolso, 1 pagamento e 1 movimento").andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/contratos/" + contrato + "/execucao").with(administrador()))
                .andExpect(jsonPath("$.empenhos", hasSize(0))).andExpect(jsonPath("$.pagamentos", hasSize(0)));
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM comum.evento_auditoria WHERE tipo = 'EXCLUSAO' AND usuario = ? AND motivo = ?
                   AND tabela = 'contratos.pagamento' AND registro_id = ?""", Integer.class, LOGIN, MOTIVO, String.valueOf(pago)))
                .isEqualTo(1);

        // contrato encerrado recebe empenho só com liberação; sem empenho, o contrato inteiro pode sair
        jdbc.update("UPDATE contratos.contrato SET situacao = 'ENCERRADO' WHERE id = ?", contrato);
        long outro = id(soComJustificativa(() -> post(empenhos), empenho(ano, "3", "10"), "CONTRATO_ENCERRADO", "encerrado"));
        String excluir = "/api/v1/contratos/" + contrato;
        enviar(liberado(delete(excluir), "EXCLUSAO_CONTRATO"), geral(), "").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(containsString("Exclua os empenhos antes")));
        mvc.perform(delete("/api/v1/empenhos/" + outro).with(geral())).andExpect(status().isNoContent());
        soComJustificativa(() -> delete(excluir), "", "EXCLUSAO_CONTRATO", "O contrato");
        mvc.perform(get(excluir).with(administrador())).andExpect(status().isNotFound());
    }

    @Test
    void despesaSemContratoTambem() throws Exception {
        int ano = 2058;
        prepararLoa(ano, "1000");
        contrato(ano, "92004800000107");
        long despesa = criar("/api/v1/despesas-sem-contrato", """
                {"unidadeGestoraId":%d,"processoAdministrativo":"0000004801/2058","situacao":"EM_EXECUCAO","objeto":"Papel",
                 "classificacaoId":%d,"fornecedorIds":[%d]}
                """.formatted(ug, buscar("/api/v1/apoio-contratos", "CLASSIFICACAO", "descricao", "Materiais de consumo em geral"), fornecedor));
        String base = "/api/v1/despesas-sem-contrato/" + despesa;
        long e = criar(base + "/empenhos", empenho(ano, "1", "1000"));
        long nota = criar("/api/v1/empenhos/" + e + "/notas-lancamento",
                "{\"ano\":2058,\"numero\":\"10\",\"data\":\"2058-01-20\",\"mesReferencia\":1,\"valor\":1000}");
        long pd = criar("/api/v1/notas-lancamento/" + nota + "/programacoes-desembolso",
                "{\"ano\":2058,\"numero\":\"20\",\"data\":\"2058-01-21\",\"valor\":1000}");
        soComJustificativa(() -> post("/api/v1/programacoes-desembolso/" + pd + "/pagamentos"),
                "{\"tipoDocumento\":\"FATURA\",\"numeroDocumento\":\"7\",\"dataPagamento\":\"2058-02-10\",\"valorDocumento\":1000}",
                "PAGAMENTO_SEM_ATESTE", "não foi atestado");
        soComJustificativa(() -> delete("/api/v1/empenhos/" + e), "", "EXCLUSAO_EM_CADEIA", "Já foram pagos R$");
        soComJustificativa(() -> delete(base), "", "EXCLUSAO_CONTRATO", "0000004801/2058");
        mvc.perform(get(base).with(administrador())).andExpect(status().isNotFound());
    }

    @Test
    void loaPublicadaECreditoEfetivado() throws Exception {
        int ano = 2059;
        prepararLoa(ano, "1000");
        long natureza = classificacao("NATUREZA", "3.3.90.39");
        mvc.perform(post("/api/v1/loas/{a}/publicacao", ano).with(administrador())).andExpect(status().isOk());

        String dotacoes = "/api/v1/loas/" + ano + "/dotacoes";
        long nova = id(soComJustificativa(() -> post(dotacoes), modeloDotacao.formatted(natureza, "500"), "LOA_PUBLICADA", "já foi publicada"));

        long credito = criar("/api/v1/loas/" + ano + "/alteracoes", """
                {"tipo":"SUPLEMENTAR","recurso":"EXCESSO_ARRECADACAO","tipoAto":"Decreto","numeroAto":"1","dataAto":"2059-03-01",
                 "dataPublicacao":"2059-03-02","justificativa":"x"}
                """);
        criar("/api/v1/alteracoes-orcamentarias/" + credito + "/itens",
                "{\"operacao\":\"ACRESCIMO\",\"dotacaoId\":%d,\"valor\":300}".formatted(dotacao));
        mvc.perform(post("/api/v1/alteracoes-orcamentarias/{i}/efetivacao", credito).with(administrador())).andExpect(status().isOk());
        // dotação com crédito não se exclui, nem pelo Administrador Geral
        enviar(liberado(delete("/api/v1/dotacoes/" + dotacao), "LOA_PUBLICADA"), geral(), "").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.liberar").doesNotExist());

        Pedido reabrir = () -> post("/api/v1/alteracoes-orcamentarias/" + credito + "/reabertura");
        enviar(reabrir.novo(), administrador(), "").andExpect(status().isUnprocessableContent());
        soComJustificativa(reabrir, "", "ALTERACAO_EFETIVADA", "volta a rascunho")
                .andExpect(jsonPath("$.situacao").value("RASCUNHO"));
        mvc.perform(get("/api/v1/loas/{a}/saldos", ano).with(administrador()))
                .andExpect(jsonPath("$.totais.atualizada").value(1500));

        soComJustificativa(() -> delete("/api/v1/dotacoes/" + nova), "", "LOA_PUBLICADA", "já foi publicada");
    }

    @Test
    void corrigeReceitaLancada() throws Exception {
        String receita = """
                {"unidadeGestoraId":1,"dataCredito":"%s","naturezaId":1,"fonteId":13,"valor":%s,"tipoDocumento":"DEPOSITO","numeroDocumento":"%s"}
                """;
        long a = criar("/api/v1/arrecadacoes", receita.formatted("2013-03-10", "40", "R-1"));
        criar("/api/v1/arrecadacoes", receita.formatted("2013-03-11", "50", "R-2"));
        String url = "/api/v1/arrecadacoes/" + a;
        soComJustificativa(() -> put(url), receita.formatted("2013-04-15", "45.50", "R-1"), "RECEITA_LANCADA", "Auditoria")
                .andExpect(jsonPath("$.valor").value(45.5)).andExpect(jsonPath("$.competencia").value(4));
        assertThat(jdbc.queryForObject("SELECT motivo FROM comum.evento_auditoria WHERE tipo = 'ALTERACAO' ORDER BY id DESC LIMIT 1", String.class))
                .isEqualTo(MOTIVO);
        // as conferências do lançamento continuam valendo
        enviar(liberado(put(url), "RECEITA_LANCADA"), geral(), receita.formatted("2013-04-15", "45.50", "R-2"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.detail").value(containsString("R-2")));
        // sair de mês fechado é outra regra
        enviar(put("/api/v1/meses-receita/2013/4"), administrador(), "{\"fechado\":true}").andExpect(status().isOk());
        enviar(liberado(put(url), "RECEITA_LANCADA"), geral(), receita.formatted("2013-05-15", "45.50", "R-1"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.liberar").value("MES_FECHADO"));
        enviar(liberado(put(url), "RECEITA_LANCADA", "MES_FECHADO"), geral(), receita.formatted("2013-05-15", "45.50", "R-1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.competencia").value(5));
        // tela aberta antes da última mudança: avisa em vez de gravar por cima
        enviar(liberado(put(url), "RECEITA_LANCADA").header("X-GRP-Versao", "Arrecadacao:" + a + ":0"), geral(),
                receita.formatted("2013-05-15", "1", "R-1")).andExpect(status().isConflict());
    }

    @Test
    void correcaoRespeitaOQueJaFoiRestituido() throws Exception {
        String receita = """
                {%s"unidadeGestoraId":1,"dataCredito":"%s","fonteId":13,"valor":%s,"tipoDocumento":"DEPOSITO"}
                """;
        String natureza = "\"naturezaId\":1,";
        String url = "/api/v1/arrecadacoes/" + criar("/api/v1/arrecadacoes", receita.formatted(natureza, "2012-03-10", "100"));
        enviar(post(url + "/movimentos"), administrador(), "{\"tipo\":\"RESTITUICAO\",\"data\":\"2012-05-10\",\"valor\":30,\"motivo\":\"x\"}")
                .andExpect(status().isCreated());
        // valor abaixo do restituído, data depois da restituição, outro ano e troca de tipo: nem com liberação
        for (String corpo : List.of(receita.formatted(natureza, "2012-03-10", "29.99"), receita.formatted(natureza, "2012-06-10", "100"),
                receita.formatted(natureza, "2011-12-10", "100"),
                receita.formatted("\"tipo\":\"TRANSFERENCIA_TESOURO\",", "2012-03-10", "100"))) {
            enviar(liberado(put(url), "RECEITA_LANCADA", "MES_FECHADO"), geral(), corpo).andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.liberar").doesNotExist());
        }
        soComJustificativa(() -> put(url), receita.formatted(natureza, "2012-04-10", "80"), "RECEITA_LANCADA", "Auditoria")
                .andExpect(jsonPath("$.valorLiquido").value(50.0));
        // o mês da restituição também muda: fechado, precisa da sua liberação, e só o geral exclui
        enviar(put("/api/v1/meses-receita/2012/5"), administrador(), "{\"fechado\":true}").andExpect(status().isOk());
        enviar(liberado(put(url), "RECEITA_LANCADA"), geral(), receita.formatted(natureza, "2012-04-10", "70"))
                .andExpect(jsonPath("$.liberar").value("MES_FECHADO"));
        enviar(put("/api/v1/meses-receita/2012/5"), administrador(), "{\"fechado\":false,\"motivo\":\"x\"}").andExpect(status().isOk());
        soComJustificativa(() -> post(url + "/exclusao"), "{\"motivo\":\"x\"}", "RECEITA_ESTORNADA", "junto com");
        mvc.perform(get("/api/v1/previsoes-receita/comparativo").param("exercicio", "2012").param("unidadeGestoraId", "1").with(administrador()))
                .andExpect(jsonPath("$.totalRealizado").value(0));
    }

    @Test
    void excluiPrevisaoComRevisoes() throws Exception {
        String zeros = "0,0,0,0,0,0,0,0,0,0,0";
        long p = criar("/api/v1/previsoes-receita", "{\"unidadeGestoraId\":1,\"exercicio\":2013,\"naturezaId\":1,\"fonteId\":13,\"valoresMensais\":[100," + zeros + "]}");
        String url = "/api/v1/previsoes-receita/" + p;
        enviar(post(url + "/revisoes"), administrador(), "{\"dataRevisao\":\"2013-02-01\",\"justificativa\":\"x\",\"valoresMensais\":[150," + zeros + "]}")
                .andExpect(status().isCreated());
        soComJustificativa(() -> delete(url), "", "EXCLUSAO_PREVISAO", "com a revisão dela");
        enviar(get(url), administrador(), "").andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM receita.revisao_previsao WHERE previsao_id = ?", Integer.class, p)).isZero();
    }

    @Test
    void receitaDeMesFechadoEEstornada() throws Exception {
        String receita = """
                {"unidadeGestoraId":1,"dataCredito":"2016-01-10","naturezaId":1,"fonteId":13,"valor":%s,"tipoDocumento":"DEPOSITO","numeroDocumento":"%s"}
                """;
        long a = criar("/api/v1/arrecadacoes", receita.formatted("40", "G-1"));
        enviar(put("/api/v1/meses-receita/2016/1"), administrador(), "{\"fechado\":true}").andExpect(status().isOk());
        soComJustificativa(() -> post("/api/v1/arrecadacoes"), receita.formatted("60", "G-2"), "MES_FECHADO", "fechado");
        soComJustificativa(() -> post("/api/v1/arrecadacoes/" + a + "/movimentos"),
                ArrecadacaoApiIT.estorno("2016-01-11", "40", "x"), "MES_FECHADO", "fechado");

        // esta exclusão esbarra em duas regras: cada uma é perguntada
        String excluir = "/api/v1/arrecadacoes/" + a + "/exclusao";
        String primeira = JsonPath.read(enviar(post(excluir), geral(), "{\"motivo\":\"x\"}")
                .andExpect(status().isUnprocessableContent()).andReturn().getResponse().getContentAsString(), "$.liberar");
        String segunda = JsonPath.read(enviar(liberado(post(excluir), primeira), geral(), "{\"motivo\":\"x\"}")
                .andExpect(status().isUnprocessableContent()).andReturn().getResponse().getContentAsString(), "$.liberar");
        assertThat(List.of(primeira, segunda)).containsExactlyInAnyOrder("MES_FECHADO", "RECEITA_ESTORNADA");
        enviar(liberado(post(excluir), primeira, segunda), geral(), "{\"motivo\":\"x\"}").andExpect(status().isNoContent());
    }

    @Test
    void liberacaoRecusadaPorOutraRegraNaoFicaNaTrilha() throws Exception {
        long antes = liberacoes();
        String receita = """
                {"unidadeGestoraId":1,"dataCredito":"2015-01-10","naturezaId":1,"fonteId":13,"valor":%s,"tipoDocumento":"DEPOSITO"}
                """;
        enviar(put("/api/v1/meses-receita/2015/1"), administrador(), "{\"fechado\":true}").andExpect(status().isOk());
        enviar(liberado(post("/api/v1/arrecadacoes"), "MES_FECHADO"), geral(), receita.formatted("-1"))
                .andExpect(status().is4xxClientError());
        assertThat(liberacoes()).isEqualTo(antes);
    }
}
