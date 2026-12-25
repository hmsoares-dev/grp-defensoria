package br.gov.sp.defensoria.grp;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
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
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Módulo de Contratos, etapa 3: empenho na dotação da LOA, liquidação, desembolso e pagamento. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ClassificacaoApiIT.Banco.class)
class ContratosExecucaoApiIT {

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

    static RequestPostProcessor operador() {
        return jwt().jwt(j -> j.subject("operador.execucao")).authorities(new SimpleGrantedAuthority("ROLE_OPERADOR"));
    }

    static RequestPostProcessor gestor() {
        return jwt().jwt(j -> j.subject("gestor.execucao")).authorities(new SimpleGrantedAuthority("ROLE_GESTOR"));
    }

    static RequestPostProcessor administrador() {
        return jwt().jwt(j -> j.subject("admin.execucao")).authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR"));
    }

    static RequestPostProcessor consulta() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_CONSULTA"));
    }

    private long id(String json) {
        return ((Integer) JsonPath.read(json, "$.id")).longValue();
    }

    private long criar(String url, RequestPostProcessor quem, String corpo) throws Exception {
        return id(mvc.perform(post(url).with(quem).contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }

    private void recusa(String metodo, String url, String corpo, String mensagem) throws Exception {
        var req = metodo.equals("PUT") ? put(url) : post(url);
        mvc.perform(req.with(operador()).contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(mensagem));
    }

    private long buscar(String url, String tipo, String campo, String valor) throws Exception {
        String json = mvc.perform(get(url).param("tipo", tipo).with(consulta())).andReturn().getResponse().getContentAsString();
        List<Integer> ids = JsonPath.read(json, "$[?(@." + campo + " == '" + valor + "')].id");
        return ids.getFirst();
    }

    private long idUg(String codigo) throws Exception {
        String json = mvc.perform(get("/api/v1/unidades-gestoras").with(consulta())).andReturn().getResponse().getContentAsString();
        List<Integer> ids = JsonPath.read(json, "$[?(@.codigo == '" + codigo + "')].id");
        return ids.getFirst();
    }

    @Test
    void cadeiaEmpenhoLiquidacaoDesembolsoPagamento() throws Exception {
        int ano = 2033;
        long ug = idUg("420101");
        long fonte = buscar("/api/v1/fontes-recurso", "", "codigo", "001.001.001");
        mvc.perform(post("/api/v1/loas").with(gestor()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"exercicio\":%d}".formatted(ano))).andExpect(status().isCreated());
        long programa = criar("/api/v1/classificacoes-despesa", administrador(), "{\"tipo\":\"PROGRAMA\",\"codigo\":\"4810\",\"descricao\":\"Programa X\"}");
        long acao = criar("/api/v1/classificacoes-despesa", administrador(), "{\"tipo\":\"ACAO\",\"codigo\":\"5810\",\"descricao\":\"Ação X\"}");
        long dotacao = criar("/api/v1/loas/" + ano + "/dotacoes", gestor(), """
                {"unidadeGestoraId":%d,"funcaoId":%d,"subfuncaoId":%d,"programaId":%d,"acaoId":%d,
                 "naturezaId":%d,"fonteId":%d,"valor":50000}
                """.formatted(ug, buscar("/api/v1/classificacoes-despesa", "FUNCAO", "codigo", "04"),
                buscar("/api/v1/classificacoes-despesa", "SUBFUNCAO", "codigo", "122"), programa, acao,
                buscar("/api/v1/classificacoes-despesa", "NATUREZA", "codigo", "3.3.90.30"), fonte));

        long f = criar("/api/v1/fornecedores", operador(),
                "{\"tipoPessoa\":\"JURIDICA\",\"documento\":\"04.252.011/0001-10\",\"nome\":\"Execução Ltda\"}");
        long modalidade = buscar("/api/v1/apoio-contratos", "MODALIDADE", "descricao", "Pregão Eletrônico");
        long contrato = criar("/api/v1/contratos", operador(), """
                {"unidadeGestoraId":%d,"numero":3001,"ano":2033,"processoAdministrativo":"2033/0000001","situacao":"EM_EXECUCAO",
                 "objeto":"Limpeza","formaContratacao":"LICITACAO","modalidadeId":%d,"valorOriginal":60000,
                 "dataInicioVigencia":"2026-01-01","prazoVigencia":12,"unidadePrazo":"MESES","fornecedorIds":[%d]}
                """.formatted(ug, modalidade, f));

        mvc.perform(get("/api/v1/contratos/" + contrato + "/dotacoes").param("ano", "2033")
                        .param("unidadeGestoraId", String.valueOf(ug)).with(consulta()))
                .andExpect(jsonPath("$[0].programaTrabalho").value("04.122.4810.5810"))
                .andExpect(jsonPath("$[0].saldo").value(50000));

        String empenho = """
                {"unidadeGestoraId":%d,"ano":2033,"numero":"%s","dataEmissao":"2033-01-10","dotacaoId":%d,
                 "fornecedorId":%d,"meses":{"1":5000,"2":5000,"3":%s}}
                """;
        // passa do valor do contrato (60.000)
        recusa("POST", "/api/v1/contratos/" + contrato + "/empenhos", empenho.formatted(ug, "00001", dotacao, f, "55000"),
                "O total empenhado (R$ 65.000,00) passaria do valor atualizado do contrato (R$ 60.000,00).");
        long e1 = criar("/api/v1/contratos/" + contrato + "/empenhos", operador(), empenho.formatted(ug, "1", dotacao, f, "5000"));
        recusa("POST", "/api/v1/contratos/" + contrato + "/empenhos", empenho.formatted(ug, "1", dotacao, f, "1"),
                "Já existe o empenho 2033NE1 nessa Unidade Gestora.");

        // liquidação: no mês 1 o programado é 5.000
        String nota = "{\"ano\":2033,\"numero\":\"%s\",\"data\":\"2033-02-05\",\"mesReferencia\":%d,\"valor\":%s}";
        recusa("POST", "/api/v1/empenhos/" + e1 + "/notas-lancamento", nota.formatted("10", 1, "5000.01"),
                "Saldo do empenho no mês 1: R$ 5.000,00. A nota de R$ 5.000,01 passa do programado.");
        recusa("POST", "/api/v1/empenhos/" + e1 + "/notas-lancamento", nota.formatted("10", 4, "10"),
                "O empenho não tem valor programado nesse mês.");
        long nl = criar("/api/v1/empenhos/" + e1 + "/notas-lancamento", operador(), nota.formatted("10", 1, "4000"));

        // programação de desembolso até o valor da nota
        String pd = "{\"ano\":2033,\"numero\":\"20\",\"data\":\"2033-02-06\",\"valor\":%s}";
        recusa("POST", "/api/v1/notas-lancamento/" + nl + "/programacoes-desembolso", pd.formatted("4000.50"),
                "Saldo da nota de lançamento: R$ 4.000,00. A programação de R$ 4.000,50 passa desse saldo.");
        long p = criar("/api/v1/notas-lancamento/" + nl + "/programacoes-desembolso", operador(), pd.formatted("4000"));

        // pagamento só com a fatura atestada
        String pagamentos = "/api/v1/programacoes-desembolso/" + p + "/pagamentos";
        String fatura = """
                {"competencia":"2026-01-01","tipoDocumento":"NOTA_FISCAL","numeroDocumento":"NF 123","dataEmissao":"2026-02-01",
                 "valorDocumento":4200,"glosaAdicional":150,"motivoGlosaAdicional":"Posto descoberto","pelaDirecao":true,
                 "dataAteste":"2026-02-03","resultados":[],"descontosMulta":[]}
                """;
        long ateste = criar("/api/v1/contratos/" + contrato + "/atestes", administrador(), fatura);
        String semAteste = """
                {"tipoDocumento":"NOTA_FISCAL","numeroDocumento":"NF 123","dataPagamento":"2033-02-10","valorDocumento":100}
                """;
        recusa("POST", pagamentos, semAteste,
                "Escolha a fatura atestada. O pagamento só é registrado depois do ateste.");
        String comAteste = semAteste.replace("{", "{\"atesteId\":" + ateste + ",");
        recusa("POST", pagamentos, comAteste, "A fatura NF 123 ainda não foi atestada.");
        mvc.perform(get("/api/v1/contratos/" + contrato + "/execucao").with(consulta()))
                .andExpect(jsonPath("$.faturas[0].atestada").value(false));
        mvc.perform(post("/api/v1/atestes/" + ateste + "/atestado").with(administrador())).andExpect(status().isOk());

        // de outro contrato não serve
        long outroContrato = criar("/api/v1/contratos", operador(), """
                {"unidadeGestoraId":%d,"numero":3002,"ano":2033,"processoAdministrativo":"2033/0000002","situacao":"EM_EXECUCAO",
                 "objeto":"Portaria","formaContratacao":"LICITACAO","modalidadeId":%d,"valorOriginal":60000,
                 "dataInicioVigencia":"2026-01-01","prazoVigencia":12,"unidadePrazo":"MESES","fornecedorIds":[%d]}
                """.formatted(ug, modalidade, f));
        long atesteDeOutro = criar("/api/v1/contratos/" + outroContrato + "/atestes", administrador(), fatura);
        recusa("POST", pagamentos, semAteste.replace("{", "{\"atesteId\":" + atesteDeOutro + ","),
                "A fatura escolhida não é deste contrato.");

        // pagamento: valor pago = documento - desconto; tipo, número e emissão vêm do ateste
        String pag = ("""
                {"atesteId":ATESTE,"tipoDocumento":"NOTA_FISCAL","numeroDocumento":"digitado errado","dataEmissao":"2033-02-01",
                 "dataPagamento":"2033-02-10","valorDocumento":%s,"desconto":%s,"recolhePrevidencia":true,
                 "parcela":1,"totalParcelas":12,"ordemBancaria":"2033OB00077"}
                """).replace("ATESTE", String.valueOf(ateste));
        recusa("POST", pagamentos, pag.formatted("4000", "0").replace("2033-02-10", "2026-02-02").replace("2033-02-01", "2026-02-01"),
                "O pagamento não pode ser anterior ao ateste da fatura (03/02/2026).");
        recusa("POST", "/api/v1/programacoes-desembolso/" + p + "/pagamentos", pag.formatted("4500", "400"),
                "Saldo da programação de desembolso: R$ 4.000,00. O valor pago de R$ 4.100,00 passa desse saldo.");
        long g1 = criar(pagamentos, operador(), pag.formatted("4100", "100"));

        // a segunda programação tem saldo, mas a fatura só tem mais R$ 50 (4.200 - 150 de glosa - 4.000 pagos)
        long nl2 = criar("/api/v1/empenhos/" + e1 + "/notas-lancamento", operador(), nota.formatted("11", 2, "1000"));
        long p2 = criar("/api/v1/notas-lancamento/" + nl2 + "/programacoes-desembolso", operador(),
                pd.replace("\"20\"", "\"21\"").formatted("1000"));
        recusa("POST", "/api/v1/programacoes-desembolso/" + p2 + "/pagamentos", pag.formatted("60", "0"),
                "A fatura NF 123 tem R$ 50,00 liberados pelo ateste. O valor pago de R$ 60,00 passa desse saldo.");
        long g2 = criar("/api/v1/programacoes-desembolso/" + p2 + "/pagamentos", operador(), pag.formatted("50", "0"));
        recusa("PUT", "/api/v1/pagamentos/" + g2, pag.formatted("51", "0"),
                "A fatura NF 123 tem R$ 50,00 liberados pelo ateste. O valor pago de R$ 51,00 passa desse saldo.");
        recusa("PUT", "/api/v1/pagamentos/" + g2, semAteste,
                "Escolha a fatura atestada. O pagamento só é registrado depois do ateste.");

        // ateste com pagamento não reabre
        mvc.perform(post("/api/v1/atestes/" + ateste + "/reabertura").with(administrador()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Esta fatura já tem pagamento registrado. Para mudar o ateste, estorne "
                        + "antes o pagamento em Execução financeira."));
        mvc.perform(delete("/api/v1/pagamentos/" + g2).with(gestor())).andExpect(status().isNoContent());
        mvc.perform(delete("/api/v1/programacoes-desembolso/" + p2).with(gestor())).andExpect(status().isNoContent());
        mvc.perform(delete("/api/v1/notas-lancamento/" + nl2).with(gestor())).andExpect(status().isNoContent());

        mvc.perform(get("/api/v1/contratos/" + contrato + "/execucao").with(consulta()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resumo.valorAtual").value(60000))
                .andExpect(jsonPath("$.resumo.empenhado").value(15000))
                .andExpect(jsonPath("$.resumo.liquidado").value(4000))
                .andExpect(jsonPath("$.resumo.pago").value(4000))
                .andExpect(jsonPath("$.resumo.saldoAEmpenhar").value(45000))
                .andExpect(jsonPath("$.resumo.aLiquidar").value(11000))
                .andExpect(jsonPath("$.empenhos[0].numeroFormatado").value("2033NE1"))
                .andExpect(jsonPath("$.empenhos[0].dotacao.saldo").value(35000))
                .andExpect(jsonPath("$.empenhos[0].liquidadoPorMes.1").value(4000))
                .andExpect(jsonPath("$.notas[0].numeroFormatado").value("2033NL10"))
                .andExpect(jsonPath("$.programacoes[0].pago").value(4000))
                .andExpect(jsonPath("$.pagamentos[0].valorPago").value(4000))
                .andExpect(jsonPath("$.pagamentos[0].empenho").value("2033NE1"))
                .andExpect(jsonPath("$.pagamentos[0].atesteId").value(ateste))
                .andExpect(jsonPath("$.pagamentos[0].numeroDocumento").value("NF 123"))
                .andExpect(jsonPath("$.pagamentos[0].dataEmissao").value("2026-02-01"))
                .andExpect(jsonPath("$.faturas[0].atestada").value(true))
                .andExpect(jsonPath("$.faturas[0].valorAPagar").value(4050))
                .andExpect(jsonPath("$.faturas[0].pago").value(4000))
                .andExpect(jsonPath("$.faturas[0].saldo").value(50));

        // pagamento anterior à regra (sem ateste) continua aparecendo; sem pagamento ligado, o ateste reabre
        jdbc.update("UPDATE contratos.pagamento SET ateste_id = NULL WHERE id = ?", g1);
        mvc.perform(get("/api/v1/contratos/" + contrato + "/execucao").with(consulta()))
                .andExpect(jsonPath("$.pagamentos[0].atesteId").value(org.hamcrest.Matchers.nullValue()));
        mvc.perform(post("/api/v1/atestes/" + ateste + "/reabertura").with(administrador())).andExpect(status().isOk());

        // programação do mês não pode ficar abaixo do liquidado
        recusa("PUT", "/api/v1/empenhos/" + e1, empenho.formatted(ug, "1", dotacao, f, "5000").replace("\"1\":5000", "\"1\":3000"),
                "No mês 1 já foram liquidados R$ 4.000,00: a programação do mês não pode ficar menor que isso.");

        // exclusões: só Gestor/Administrador e de trás para frente
        mvc.perform(delete("/api/v1/empenhos/" + e1).with(operador())).andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/empenhos/" + e1).with(gestor()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("O empenho tem nota de lançamento: exclua as notas antes ou anule o empenho."));
        mvc.perform(delete("/api/v1/notas-lancamento/" + nl).with(gestor()))
                .andExpect(jsonPath("$.detail").value("A nota tem programação de desembolso: exclua as programações antes ou estorne a nota."));
    }
}
