package br.gov.sp.defensoria.grp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.gov.sp.defensoria.grp.comum.regras.DiasUteis;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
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

/** Limites de lei em Tabelas, calendário, ordem empenho, ateste, liquidação e pagamento, e retenção de impostos. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ClassificacaoApiIT.Banco.class)
class LimitesEOrdemDaDespesaApiIT {

    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    DiasUteis diasUteis;

    /** As outras classes usam o mesmo banco e contam com as regras iniciais. */
    @AfterEach
    void voltarAoInicio() {
        jdbc.update("DELETE FROM comum.regra_vigencia WHERE criado_por <> 'migracao'");
        jdbc.update("""
                UPDATE comum.regra_vigencia v SET fim = NULL WHERE NOT EXISTS
                (SELECT 1 FROM comum.regra_vigencia n WHERE n.regra = v.regra AND n.inicio > v.inicio)""");
        jdbc.update("DELETE FROM comum.dia_nao_util WHERE criado_por <> 'migracao'");
        jdbc.update("UPDATE comum.dia_nao_util SET fim = NULL, motivo_fim = NULL");
    }

    private ResultActions enviar(MockHttpServletRequestBuilder r, String papel, String corpo) throws Exception {
        return mvc.perform(r.contentType(MediaType.APPLICATION_JSON).content(corpo)
                .with(jwt().jwt(j -> j.subject("ordem." + papel.toLowerCase())).authorities(new SimpleGrantedAuthority("ROLE_" + papel))));
    }

    private long criar(String url, String corpo) throws Exception {
        String json = enviar(post(url), "ADMINISTRADOR", corpo).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.id")).longValue();
    }

    private void recusa(MockHttpServletRequestBuilder r, String corpo, String mensagem) throws Exception {
        enviar(r, "ADMINISTRADOR", corpo).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail", containsString(mensagem)));
    }

    private long buscar(String url, String tipo, String campo, String valor) throws Exception {
        String json = enviar(get(url).param("tipo", tipo), "ADMINISTRADOR", "").andReturn().getResponse().getContentAsString();
        List<Integer> ids = JsonPath.read(json, "$[?(@." + campo + " == '" + valor + "')].id");
        return ids.getFirst();
    }

    private ResultActions mudarRegra(String regra, String valor, LocalDate inicio) throws Exception {
        return enviar(post("/api/v1/regras-sistema/{r}/vigencias", regra), "ADMINISTRADOR",
                "{\"valor\":\"%s\",\"inicio\":\"%s\",\"motivo\":\"Lei nova\"}".formatted(valor, inicio));
    }

    private long contrato(int numero, long fornecedor, boolean reforma) throws Exception {
        return criar("/api/v1/contratos", """
                {"unidadeGestoraId":%d,"numero":%d,"ano":2026,"processoAdministrativo":"2026/009%d","situacao":"EM_EXECUCAO",
                 "objeto":"Limpeza","formaContratacao":"LICITACAO","modalidadeId":%d,"valorOriginal":50000,"reforma":%s,
                 "dataInicioVigencia":"2026-01-01","prazoVigencia":12,"unidadePrazo":"MESES","fornecedorIds":[%d]}
                """.formatted(buscar("/api/v1/unidades-gestoras", "", "codigo", "420101"), numero, numero,
                buscar("/api/v1/apoio-contratos", "MODALIDADE", "descricao", "Pregão Eletrônico"), reforma, fornecedor));
    }

    @Test
    void limiteEmNumeroMudaSoDentroDaFaixaEDeHojeEmDiante() throws Exception {
        LocalDate hoje = LocalDate.now();
        // CNPJ alfanumérico (Receita Federal), com pontuação e minúsculas
        long f = criar("/api/v1/fornecedores",
                "{\"tipoPessoa\":\"JURIDICA\",\"documento\":\"7g.rpa.930/1k01-69\",\"nome\":\"Fornecedor Alfa\"}");
        long comum = contrato(9301, f, false);
        long reforma = contrato(9302, f, true);
        enviar(get("/api/v1/contratos/" + comum + "/aditivos"), "CONSULTA", "").andExpect(jsonPath("$.limiteAcrescimo").value(25));
        enviar(get("/api/v1/contratos/" + reforma + "/aditivos"), "CONSULTA", "").andExpect(jsonPath("$.limiteAcrescimo").value(50));

        recusa(post("/api/v1/regras-sistema/CONTRATO_ACRESCIMO_MAXIMO/vigencias"),
                "{\"valor\":\"30\",\"inicio\":\"%s\",\"motivo\":\"x\"}".formatted(hoje.minusDays(1)), "hoje");
        for (String invalido : new String[] {"abc", "-1", "101", "25.123"}) {
            mudarRegra("CONTRATO_ACRESCIMO_MAXIMO", invalido, hoje).andExpect(status().isUnprocessableContent());
        }
        // o mínimo não passa do máximo
        mudarRegra("SANCAO_MULTA_MINIMA", "31", hoje).andExpect(status().isUnprocessableContent());
        // cada faixa do aviso de vencimento vai até onde a seguinte deixa; o prazo do atestado é um dia que todo mês tem
        mudarRegra("CONTRATO_AVISO_VENCIMENTO_1", "76", hoje).andExpect(status().isUnprocessableContent());
        mudarRegra("ATA_AVISO_VENCIMENTO_4", "119", hoje).andExpect(status().isUnprocessableContent());
        mudarRegra("CONTRATO_AVISO_VENCIMENTO_1", "75", hoje).andExpect(status().isCreated());
        mudarRegra("FROTA_PRAZO_LOCACAO", "29", hoje).andExpect(status().isUnprocessableContent());
        mudarRegra("CONTRATO_ACRESCIMO_MAXIMO", "30", hoje).andExpect(status().isCreated());
        enviar(get("/api/v1/regras-sistema"), "CONSULTA", "")
                .andExpect(jsonPath("$.regras[?(@.codigo == 'CONTRATO_ACRESCIMO_MAXIMO')].vigencias[0].valor").value(hasItem("30")))
                .andExpect(jsonPath("$.regras[?(@.codigo == 'CONTRATO_ACRESCIMO_MAXIMO')].vigencias[1].fim")
                        .value(hasItem(hoje.minusDays(1).toString())));
    }

    @Test
    void calendarioMudaOsPrazosEmDiasUteis() throws Exception {
        LocalDate segunda = LocalDate.of(2031, 3, 10);
        assertThat(diasUteis.somar(segunda, 1)).isEqualTo(segunda.plusDays(1));
        String dia = "{\"nome\":\"Ponto facultativo\",\"tipo\":\"DATA_UNICA\",\"data\":\"%s\",\"motivo\":\"Ato da Defensoria\"}";
        enviar(post("/api/v1/dias-nao-uteis"), "GESTOR", dia.formatted("2031-03-11")).andExpect(status().isForbidden());
        recusa(post("/api/v1/dias-nao-uteis"), dia.formatted("2020-03-11"), "hoje");
        long id = criar("/api/v1/dias-nao-uteis", dia.formatted("2031-03-11"));
        assertThat(diasUteis.somar(segunda, 1)).isEqualTo(segunda.plusDays(2));
        enviar(delete("/api/v1/dias-nao-uteis/" + id), "ADMINISTRADOR", "").andExpect(status().isNoContent());
        assertThat(diasUteis.somar(segunda, 1)).isEqualTo(segunda.plusDays(1));
        // Carnaval de 2031: 24 e 25 de fevereiro
        assertThat(diasUteis.somar(LocalDate.of(2031, 2, 21), 1)).isEqualTo(LocalDate.of(2031, 2, 26));
        enviar(get("/api/v1/dias-nao-uteis"), "CONSULTA", "").andExpect(jsonPath("$.podeAlterar").value(false))
                .andExpect(jsonPath("$.dias", hasSize(15)));
    }

    @Test
    void cnpjInvalidoERecusadoTambemComLetras() throws Exception {
        String ug = "{\"codigo\":\"429077\",\"nome\":\"UG letras\",\"cnpj\":\"%s\",\"usaReceita\":true}";
        recusa(post("/api/v1/tabelas/unidades-gestoras"), ug.formatted("12.ABC.345/01DE-36"), "CNPJ");
        criar("/api/v1/tabelas/unidades-gestoras", ug.formatted("12.ABC.345/01DE-35"));
        enviar(get("/api/v1/tabelas/unidades-gestoras"), "ADMINISTRADOR", "")
                .andExpect(jsonPath("$[?(@.codigo == '429077')].cnpj").value(hasItem("12ABC34501DE35")));
    }

    @Test
    void empenhoAtesteLiquidacaoPagamentoERetencao() throws Exception {
        long ug = buscar("/api/v1/unidades-gestoras", "", "codigo", "420101");
        criar("/api/v1/loas", "{\"exercicio\":2053}");
        long programa = criar("/api/v1/classificacoes-despesa", "{\"tipo\":\"PROGRAMA\",\"codigo\":\"4853\",\"descricao\":\"P\"}");
        long acao = criar("/api/v1/classificacoes-despesa", "{\"tipo\":\"ACAO\",\"codigo\":\"5853\",\"descricao\":\"A\"}");
        long dotacao = criar("/api/v1/loas/2053/dotacoes", """
                {"unidadeGestoraId":%d,"funcaoId":%d,"subfuncaoId":%d,"programaId":%d,"acaoId":%d,"naturezaId":%d,"fonteId":%d,"valor":50000}
                """.formatted(ug, buscar("/api/v1/classificacoes-despesa", "FUNCAO", "codigo", "04"),
                buscar("/api/v1/classificacoes-despesa", "SUBFUNCAO", "codigo", "122"), programa, acao,
                buscar("/api/v1/classificacoes-despesa", "NATUREZA", "codigo", "3.3.90.39"),
                buscar("/api/v1/fontes-recurso", "", "codigo", "001.001.001")));
        long f = criar("/api/v1/fornecedores", "{\"tipoPessoa\":\"JURIDICA\",\"documento\":\"90461009000192\",\"nome\":\"Fornecedor Ordem\"}");
        long contrato = contrato(9303, f, false);
        long empenho = criar("/api/v1/contratos/" + contrato + "/empenhos", """
                {"unidadeGestoraId":%d,"ano":2053,"numero":"1","dataEmissao":"2053-01-10","dotacaoId":%d,"fornecedorId":%d,"meses":{"1":10000}}
                """.formatted(ug, dotacao, f));
        String fatura = """
                {"competencia":"2026-01-01","tipoDocumento":"NOTA_FISCAL","numeroDocumento":"%s","dataEmissao":"2026-02-01",
                 "valorDocumento":%s,"glosaAdicional":%s,"motivoGlosaAdicional":%s,"pelaDirecao":true,"dataAteste":"2026-02-03",
                 "resultados":[],"descontosMulta":[]}
                """;
        long ateste = criar("/api/v1/contratos/" + contrato + "/atestes", fatura.formatted("NF 1", "4200", "200", "\"Posto vazio\""));
        long outro = criar("/api/v1/contratos/" + contrato + "/atestes", fatura.formatted("NF 2", "500", "0", "null"));

        // 1) sem ateste não liquida
        String notas = "/api/v1/empenhos/" + empenho + "/notas-lancamento";
        String nota = "{\"ano\":2053,\"numero\":\"%s\",\"data\":\"2053-02-05\",\"mesReferencia\":1,\"valor\":%s,\"atesteId\":%s}";
        recusa(post(notas), nota.formatted("1", "4000", "null"), "Escolha a fatura atestada. A liquidação só é registrada depois do ateste.");
        recusa(post(notas), nota.formatted("1", "4000", ateste), "A fatura NF 1 ainda não foi atestada.");
        enviar(post("/api/v1/atestes/" + ateste + "/atestado"), "ADMINISTRADOR", "").andExpect(status().isOk());
        enviar(post("/api/v1/atestes/" + outro + "/atestado"), "ADMINISTRADOR", "").andExpect(status().isOk());

        // 2) liquida até o valor atestado (4.200 - 200 de glosa)
        recusa(post(notas), nota.formatted("1", "4000.01", ateste), "R$ 4.000,00 atestados a liquidar");
        long nl = criar(notas, nota.formatted("1", "4000", ateste));
        recusa(post(notas), nota.formatted("2", "1", ateste), "R$ 0,00 atestados a liquidar");
        enviar(get("/api/v1/contratos/" + contrato + "/execucao"), "CONSULTA", "")
                .andExpect(jsonPath("$.notas[0].fatura").value("NF 1")).andExpect(jsonPath("$.notas[0].semAteste").value(false))
                .andExpect(jsonPath("$.faturas[?(@.atesteId == " + ateste + ")].saldoALiquidar").value(hasItem(0.0)));
        recusa(post("/api/v1/atestes/" + ateste + "/reabertura"), "", "já foi liquidada na nota 2053NL1");

        // 3) paga a fatura da nota, com os impostos lançados pelo valor
        long pd = criar("/api/v1/notas-lancamento/" + nl + "/programacoes-desembolso",
                "{\"ano\":2053,\"numero\":\"1\",\"data\":\"2053-02-06\",\"valor\":4000}");
        long ir = tributo("IRRF");
        long inss = tributo("INSS");
        String pagamentos = "/api/v1/programacoes-desembolso/" + pd + "/pagamentos";
        String pagamento = "{\"atesteId\":%s,\"tipoDocumento\":\"NOTA_FISCAL\",\"numeroDocumento\":\"NF 1\",\"dataPagamento\":\"2053-02-10\","
                + "\"valorDocumento\":4200,\"desconto\":200,\"retencoes\":[%s]}";
        recusa(post(pagamentos), pagamento.formatted(outro, ""), "liquidou outra fatura");
        recusa(post(pagamentos), pagamento.formatted("null", "{\"tributoId\":%1$d,\"valor\":1},{\"tributoId\":%1$d,\"valor\":1}".formatted(ir)), "informado duas vezes");
        for (String invalido : new String[] {"null", "0", "-5", "1.234"}) {
            enviar(post(pagamentos), "ADMINISTRADOR", pagamento.formatted("null",
                    "{\"tributoId\":%d,\"valor\":%s}".formatted(ir, invalido))).andExpect(status().is4xxClientError());
        }
        recusa(post(pagamentos), pagamento.formatted("null", "{\"tributoId\":%d,\"valor\":4000}".formatted(ir)), "menores que o valor a pagar");
        long pago = criar(pagamentos, pagamento.formatted("null",
                "{\"tributoId\":%d,\"valor\":201.60},{\"tributoId\":%d,\"valor\":35}".formatted(ir, inss)));
        execucaoDoPagamento(contrato, 4000.00, 236.60, 3763.40);
        // o estorno de metade devolve metade dos impostos
        criar("/api/v1/pagamentos/" + pago + "/estorno", "{\"data\":\"2053-03-10\",\"valor\":2000,\"motivo\":\"Erro\"}");
        execucaoDoPagamento(contrato, 2000.00, 118.30, 1881.70);
    }

    private void execucaoDoPagamento(long contrato, double pago, double retido, double liquido) throws Exception {
        enviar(get("/api/v1/contratos/" + contrato + "/execucao"), "CONSULTA", "")
                .andExpect(jsonPath("$.pagamentos[0].atesteId").isNumber())
                .andExpect(jsonPath("$.pagamentos[0].valorPago").value(pago))
                .andExpect(jsonPath("$.pagamentos[0].retencoes", hasSize(2)))
                .andExpect(jsonPath("$.pagamentos[0].valorRetido").value(retido))
                .andExpect(jsonPath("$.pagamentos[0].valorLiquido").value(liquido))
                .andExpect(jsonPath("$.resumo.retido").value(retido));
    }

    private long tributo(String nome) throws Exception {
        String json = enviar(get("/api/v1/tributos-retencao"), "CONSULTA", "").andReturn().getResponse().getContentAsString();
        List<Integer> ids = JsonPath.read(json, "$.tributos[?(@.nome == '" + nome + "')].id");
        return ids.getFirst();
    }

    @Test
    void impostoTemPeriodoDeUsoEHistorico() throws Exception {
        LocalDate hoje = LocalDate.now();
        String novo = "{\"nome\":\"Imposto de teste\",\"vigencia\":{\"inicio\":\"%s\",\"motivo\":\"Teste\"}}";
        enviar(post("/api/v1/tributos-retencao"), "GESTOR", novo.formatted(hoje)).andExpect(status().isForbidden());
        recusa(post("/api/v1/tributos-retencao"), novo.formatted(hoje.minusDays(1)), "a partir de hoje");
        long id = criar("/api/v1/tributos-retencao", novo.formatted(hoje));
        recusa(post("/api/v1/tributos-retencao"), novo.formatted(hoje), "Já existe um imposto com esse nome");

        String url = "/api/v1/tributos-retencao/" + id;
        String retomada = "{\"inicio\":\"%s\",\"motivo\":\"Norma nova\"}";
        recusa(post(url + "/vigencias"), retomada.formatted(hoje.plusDays(1)), "já está em uso");
        enviar(post(url + "/fim"), "ADMINISTRADOR", "{\"aPartirDe\":\"%s\"}".formatted(hoje.plusDays(3))).andExpect(status().isOk());
        recusa(post(url + "/vigencias"), retomada.formatted(hoje.plusDays(2)), "Escolha uma data depois");
        criar(url + "/vigencias", retomada.formatted(hoje.plusDays(5)));
        enviar(get("/api/v1/tributos-retencao"), "ADMINISTRADOR", "").andExpect(jsonPath("$.podeAlterar").value(true))
                .andExpect(jsonPath("$.tributos[?(@.id == " + id + ")].vigencias[0].inicio").value(hasItem(hoje.plusDays(5).toString())))
                .andExpect(jsonPath("$.tributos[?(@.id == " + id + ")].vigencias[1].fim").value(hasItem(hoje.plusDays(2).toString())));
        recusa(post(url + "/fim"), "{\"aPartirDe\":\"%s\"}".formatted(hoje.plusDays(9)), "já tem início marcado");
        enviar(put(url), "ADMINISTRADOR", "{}").andExpect(status().is4xxClientError());
        jdbc.update("DELETE FROM contratos.vigencia_tributo WHERE tributo_id = ?", id);
        jdbc.update("DELETE FROM contratos.tributo_retencao WHERE id = ?", id);
    }
}
