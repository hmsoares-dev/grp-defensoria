package br.gov.sp.defensoria.grp;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Execução orçamentária: remanejamento, crédito especial e saldo das dotações com os empenhos. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ClassificacaoApiIT.Banco.class)
class ExecucaoOrcamentariaApiIT {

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
        return jwt().jwt(j -> j.subject("operador.exec")).authorities(new SimpleGrantedAuthority("ROLE_OPERADOR"));
    }

    static RequestPostProcessor gestor() {
        return jwt().jwt(j -> j.subject("gestor.exec")).authorities(new SimpleGrantedAuthority("ROLE_GESTOR"));
    }

    static RequestPostProcessor administrador() {
        return jwt().jwt(j -> j.subject("admin.exec")).authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR"));
    }

    static RequestPostProcessor consulta() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_CONSULTA"));
    }

    private long id(String json) {
        return ((Integer) JsonPath.read(json, "$.id")).longValue();
    }

    private ResultActions enviar(String url, RequestPostProcessor quem, String corpo) throws Exception {
        return mvc.perform(post(url).with(quem).contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    private ResultActions alterarItem(long alteracao, long item, String valor) throws Exception {
        return mvc.perform(put("/api/v1/alteracoes-orcamentarias/{a}/itens/{i}", alteracao, item).with(gestor())
                .contentType(MediaType.APPLICATION_JSON).content("{\"valor\":" + valor + "}"));
    }

    private long criar(String url, RequestPostProcessor quem, String corpo) throws Exception {
        return id(enviar(url, quem, corpo).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }

    private long buscar(String url, String tipo, String campo, String valor) throws Exception {
        String json = mvc.perform(get(url).param("tipo", tipo).with(consulta())).andReturn().getResponse().getContentAsString();
        List<Integer> ids = JsonPath.read(json, "$[?(@." + campo + " == '" + valor + "')].id");
        return ids.getFirst();
    }

    private long natureza(String codigo) throws Exception {
        return buscar("/api/v1/classificacoes-despesa", "NATUREZA", "codigo", codigo);
    }

    @Test
    void remanejamentoCreditoEspecialESaldoComEmpenhos() throws Exception {
        int ano = 2036;
        String json = mvc.perform(get("/api/v1/unidades-gestoras").with(consulta())).andReturn().getResponse().getContentAsString();
        long ug = ((List<Integer>) JsonPath.read(json, "$[?(@.codigo == '420101')].id")).getFirst();
        long fonte = buscar("/api/v1/fontes-recurso", "", "codigo", "001.001.001");
        long funcao = buscar("/api/v1/classificacoes-despesa", "FUNCAO", "codigo", "04");
        long subfuncao = buscar("/api/v1/classificacoes-despesa", "SUBFUNCAO", "codigo", "122");
        long programa = criar("/api/v1/classificacoes-despesa", administrador(), "{\"tipo\":\"PROGRAMA\",\"codigo\":\"4830\",\"descricao\":\"Programa E\"}");
        long acao = criar("/api/v1/classificacoes-despesa", administrador(), "{\"tipo\":\"ACAO\",\"codigo\":\"5830\",\"descricao\":\"Ação E\"}");
        criar("/api/v1/loas", gestor(), """
                {"exercicio":%d,"numeroLei":"18.900","dataLei":"2035-12-20","dataPublicacao":"2035-12-21"}
                """.formatted(ano));
        String dotacao = """
                {"unidadeGestoraId":%d,"funcaoId":%d,"subfuncaoId":%d,"programaId":%d,"acaoId":%d,
                 "naturezaId":%d,"fonteId":%d,"valor":%s}
                """;
        long a = criar("/api/v1/loas/" + ano + "/dotacoes", gestor(),
                dotacao.formatted(ug, funcao, subfuncao, programa, acao, natureza("3.3.90.30"), fonte, "1000"));
        long b = criar("/api/v1/loas/" + ano + "/dotacoes", gestor(),
                dotacao.formatted(ug, funcao, subfuncao, programa, acao, natureza("3.3.90.39"), fonte, "500"));

        String remanejamento = """
                {"tipo":"REMANEJAMENTO","tipoAto":"Decreto","numeroAto":"70.001","dataAto":"2036-03-10",
                 "justificativa":"Reforço de serviços"}
                """;
        // Antes de publicar a LOA, a mudança é direto na LOA
        enviar("/api/v1/loas/" + ano + "/alteracoes", gestor(), remanejamento)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(startsWith("A LOA de 2036 ainda não foi publicada")));
        mvc.perform(post("/api/v1/loas/{a}/publicacao", ano).with(administrador())).andExpect(status().isOk());

        // Empenho de despesa sem contrato na dotação A, com liquidação
        long fornecedor = criar("/api/v1/fornecedores", operador(),
                "{\"tipoPessoa\":\"JURIDICA\",\"documento\":\"58361427000103\",\"nome\":\"Papelaria Exec Ltda\"}");
        long classificacao = buscar("/api/v1/apoio-contratos", "CLASSIFICACAO", "descricao", "Materiais de consumo em geral");
        long despesa = criar("/api/v1/despesas-sem-contrato", operador(), """
                {"unidadeGestoraId":%d,"processoAdministrativo":"0000003001/2036","situacao":"EM_EXECUCAO",
                 "objeto":"Papel","classificacaoId":%d,"fornecedorIds":[%d]}
                """.formatted(ug, classificacao, fornecedor));
        String empenho = """
                {"unidadeGestoraId":%d,"ano":2036,"numero":"%s","dataEmissao":"2036-02-10","dotacaoId":%d,
                 "fornecedorId":%d,"meses":{"2":%s}}
                """;
        long e = criar("/api/v1/despesas-sem-contrato/" + despesa + "/empenhos", operador(),
                empenho.formatted(ug, "3001", a, fornecedor, "300"));
        criar("/api/v1/empenhos/" + e + "/notas-lancamento", operador(),
                "{\"ano\":2036,\"numero\":\"3001\",\"data\":\"2036-02-20\",\"mesReferencia\":2,\"valor\":100}");

        mvc.perform(get("/api/v1/loas/{a}/saldos", ano).param("naturezaId", String.valueOf(natureza("3.3.90.30")))
                        .with(consulta()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itens", hasSize(1)))
                .andExpect(jsonPath("$.itens[0].valores.inicial").value(1000))
                .andExpect(jsonPath("$.itens[0].valores.empenhado").value(300))
                .andExpect(jsonPath("$.itens[0].valores.liquidado").value(100))
                .andExpect(jsonPath("$.itens[0].valores.disponivel").value(700));

        // Remanejamento: rascunho do Gestor, efetivação só do Administrador
        enviar("/api/v1/loas/" + ano + "/alteracoes", operador(), remanejamento).andExpect(status().isForbidden());
        long rem = criar("/api/v1/loas/" + ano + "/alteracoes", gestor(), remanejamento);
        String r1 = enviar("/api/v1/alteracoes-orcamentarias/" + rem + "/itens", gestor(),
                "{\"operacao\":\"REDUCAO\",\"dotacaoId\":%d,\"valor\":800}".formatted(a))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.numero").value(1))
                .andExpect(jsonPath("$.itens[0].saldoAtual.disponivel").value(700))
                .andReturn().getResponse().getContentAsString();
        long itemReducao = ((Integer) JsonPath.read(r1, "$.itens[0].id")).longValue();
        String r2 = enviar("/api/v1/alteracoes-orcamentarias/" + rem + "/itens", gestor(),
                "{\"operacao\":\"ACRESCIMO\",\"dotacaoId\":%d,\"valor\":800}".formatted(b))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long itemAcrescimo = ((Integer) JsonPath.read(r2, "$.itens[1].id")).longValue();
        enviar("/api/v1/alteracoes-orcamentarias/" + rem + "/itens", gestor(),
                "{\"operacao\":\"ACRESCIMO\",\"dotacaoId\":%d,\"valor\":10}".formatted(b))
                .andExpect(status().isUnprocessableContent());

        mvc.perform(post("/api/v1/alteracoes-orcamentarias/{id}/efetivacao", rem).with(gestor()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/alteracoes-orcamentarias/{id}/efetivacao", rem).with(administrador()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(startsWith("A dotação 04.122.4830.5830 · 3.3.90.30 tem saldo disponível de R$")));
        alterarItem(rem, itemReducao, "700").andExpect(status().isOk());
        mvc.perform(post("/api/v1/alteracoes-orcamentarias/{id}/efetivacao", rem).with(administrador()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(startsWith("O total reduzido")));
        alterarItem(rem, itemAcrescimo, "700").andExpect(status().isOk());
        mvc.perform(post("/api/v1/alteracoes-orcamentarias/{id}/efetivacao", rem).with(administrador()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("EFETIVADA"))
                .andExpect(jsonPath("$.efetivadaPor").value("admin.exec"));

        // Efetivada fica travada
        mvc.perform(delete("/api/v1/alteracoes-orcamentarias/{id}", rem).with(gestor()))
                .andExpect(status().isUnprocessableContent());
        alterarItem(rem, itemAcrescimo, "1").andExpect(status().isUnprocessableContent());

        // Saldos: A ficou sem saldo; B foi reforçada
        mvc.perform(get("/api/v1/loas/{a}/saldos", ano).with(consulta()))
                .andExpect(jsonPath("$.itens", hasSize(2)))
                .andExpect(jsonPath("$.itens[0].valores.reduzido").value(700))
                .andExpect(jsonPath("$.itens[0].valores.atualizada").value(300))
                .andExpect(jsonPath("$.itens[0].valores.disponivel").value(0))
                .andExpect(jsonPath("$.itens[1].valores.suplementado").value(700))
                .andExpect(jsonPath("$.itens[1].valores.atualizada").value(1200))
                .andExpect(jsonPath("$.totais.atualizada").value(1500));

        // Sem saldo, não há empenho na dotação A (art. 59 da Lei 4.320)
        enviar("/api/v1/despesas-sem-contrato/" + despesa + "/empenhos", operador(),
                empenho.formatted(ug, "3002", a, fornecedor, "1"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(startsWith("A dotação 04.122.4830.5830 · 3.3.90.30 tem saldo disponível de R$")));
        criar("/api/v1/despesas-sem-contrato/" + despesa + "/empenhos", operador(),
                empenho.formatted(ug, "3003", b, fornecedor, "1200"));

        // Crédito especial: só dotação nova, coberto por excesso de arrecadação
        long esp = criar("/api/v1/loas/" + ano + "/alteracoes", gestor(), """
                {"tipo":"ESPECIAL","recurso":"EXCESSO_ARRECADACAO","tipoAto":"Decreto","numeroAto":"70.050",
                 "dataAto":"2036-05-02","dataPublicacao":"2036-05-03"}
                """);
        enviar("/api/v1/alteracoes-orcamentarias/" + esp + "/itens", gestor(),
                "{\"operacao\":\"ACRESCIMO\",\"dotacaoId\":%d,\"valor\":50}".formatted(a))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(startsWith("Crédito especial cria dotação nova")));
        enviar("/api/v1/alteracoes-orcamentarias/" + esp + "/itens", gestor(), """
                {"operacao":"ACRESCIMO","unidadeGestoraId":%d,"funcaoId":%d,"subfuncaoId":%d,"programaId":%d,
                 "acaoId":%d,"naturezaId":%d,"fonteId":%d,"valor":400}
                """.formatted(ug, funcao, subfuncao, programa, acao, natureza("3.3.90.30"), fonte))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(startsWith("Já existe dotação com essa UG")));
        enviar("/api/v1/alteracoes-orcamentarias/" + esp + "/itens", gestor(), """
                {"operacao":"ACRESCIMO","unidadeGestoraId":%d,"funcaoId":%d,"subfuncaoId":%d,"programaId":%d,
                 "acaoId":%d,"naturezaId":%d,"fonteId":%d,"valor":400}
                """.formatted(ug, funcao, subfuncao, programa, acao, natureza("4.4.90.52"), fonte))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.itens[0].dotacaoNova").value(true))
                .andExpect(jsonPath("$.itens[0].dotacao.programaTrabalho").value("04.122.4830.5830"));
        mvc.perform(post("/api/v1/alteracoes-orcamentarias/{id}/efetivacao", esp).with(administrador()))
                .andExpect(status().isOk());

        mvc.perform(get("/api/v1/loas/{a}/saldos", ano).param("naturezaId", String.valueOf(natureza("4.4.90.52")))
                        .with(consulta()))
                .andExpect(jsonPath("$.itens", hasSize(1)))
                .andExpect(jsonPath("$.itens[0].dotacao.criadaPorAlteracao").value(2))
                .andExpect(jsonPath("$.itens[0].valores.inicial").value(0))
                .andExpect(jsonPath("$.itens[0].valores.atualizada").value(400));
        // A dotação criada pelo crédito não aparece na despesa fixada da LOA, mas pode ser empenhada
        mvc.perform(get("/api/v1/loas/{a}/dotacoes", ano).with(consulta()))
                .andExpect(jsonPath("$.itens", hasSize(2)));
        mvc.perform(get("/api/v1/despesas-sem-contrato/{d}/dotacoes", despesa).param("ano", "2036")
                        .param("unidadeGestoraId", String.valueOf(ug)).with(consulta()))
                .andExpect(jsonPath("$", hasSize(3)));

        // Detalhe da dotação A: movimento e empenho
        mvc.perform(get("/api/v1/dotacoes/{id}/saldo", a).with(consulta()))
                .andExpect(jsonPath("$.movimentos", hasSize(1)))
                .andExpect(jsonPath("$.movimentos[0].operacao").value("REDUCAO"))
                .andExpect(jsonPath("$.movimentos[0].ato").value("Decreto nº 70.001"))
                .andExpect(jsonPath("$.empenhos", hasSize(1)))
                .andExpect(jsonPath("$.empenhos[0].numero").value("2036NE3001"))
                .andExpect(jsonPath("$.empenhos[0].origem").value("DESPESA"))
                .andExpect(jsonPath("$.empenhos[0].liquidado").value(100));

        mvc.perform(get("/api/v1/loas/{a}/alteracoes", ano).with(consulta()))
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].numero").value(2))
                .andExpect(jsonPath("$[0].totalAcrescimos").value(400));
    }
}
