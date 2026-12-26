package br.gov.sp.defensoria.grp;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Receita prevista (LOA + revisões) e comparativo previsto x realizado contra um PostgreSQL real. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ClassificacaoApiIT.Banco.class)
class PrevisaoReceitaApiIT {

    @Autowired
    MockMvc mvc;

    static RequestPostProcessor gestor() {
        return jwt().jwt(j -> j.subject("gestor.teste")).authorities(new SimpleGrantedAuthority("ROLE_GESTOR"));
    }

    static RequestPostProcessor operador() {
        return jwt().jwt(j -> j.subject("operador.teste")).authorities(new SimpleGrantedAuthority("ROLE_OPERADOR"));
    }

    static RequestPostProcessor consulta() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_CONSULTA"));
    }

    // UG 2 = FAJ 420030 (as outras classes de teste usam a UG 1), natureza 2 = 1321.00.11
    /** 12 meses com o mesmo valor mensal. */
    static String meses(String mensal) {
        return "[" + String.join(",", java.util.Collections.nCopies(12, mensal)) + "]";
    }

    static String previsao(int fonte, String mensal) {
        return previsao(2026, fonte, meses(mensal));
    }

    static String previsao(int exercicio, int fonte, String meses) {
        return """
                {"unidadeGestoraId":2,"exercicio":%d,"naturezaId":2,"fonteId":%d,"valoresMensais":%s,
                 "atoLoa":"Lei 18.000/2025"}
                """.formatted(exercicio, fonte, meses);
    }

    static String revisao(String data, String meses, String justificativa) {
        return """
                {"dataRevisao":"%s","valoresMensais":%s,"ato":"Decreto 1/2026","justificativa":"%s"}
                """.formatted(data, meses, justificativa);
    }

    /** Janeiro a março com 10.000; abril a dezembro com o valor informado. */
    static String mesesRevisados(String aPartirDeAbril) {
        return "[10000,10000,10000," + String.join(",", java.util.Collections.nCopies(9, aPartirDeAbril)) + "]";
    }

    @Test
    void incluiPrevisaoRevisaGuardandoHistoricoECompara() throws Exception {
        String resposta = mvc.perform(post("/api/v1/previsoes-receita").with(gestor())
                        .contentType(MediaType.APPLICATION_JSON).content(previsao(11, "10000")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.valorInicial").value(120000.00))
                .andExpect(jsonPath("$.valorAtual").value(120000.00))
                .andExpect(jsonPath("$.mesesIniciais[11]").value(10000.00))
                .andExpect(jsonPath("$.quantidadeRevisoes").value(0))
                .andExpect(jsonPath("$.criadoPor").value("gestor.teste"))
                .andReturn().getResponse().getContentAsString();
        int id = JsonPath.read(resposta, "$.id");

        // a mesma UG + exercício + natureza + fonte não pode ter duas previsões iniciais
        mvc.perform(post("/api/v1/previsoes-receita").with(gestor())
                        .contentType(MediaType.APPLICATION_JSON).content(previsao(11, "5")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.startsWith("Já existe previsão de 2026")));

        // operador não inclui previsão nem revisa
        mvc.perform(post("/api/v1/previsoes-receita").with(operador())
                        .contentType(MediaType.APPLICATION_JSON).content(previsao(13, "5")))
                .andExpect(status().isForbidden());

        mvc.perform(post("/api/v1/previsoes-receita/" + id + "/revisoes").with(gestor())
                        .contentType(MediaType.APPLICATION_JSON).content(revisao("2026-04-15", mesesRevisados("12000"), "Reestimativa 1º quadrimestre")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.previsao.valorInicial").value(120000.00))
                .andExpect(jsonPath("$.previsao.valorAtual").value(138000.00))
                .andExpect(jsonPath("$.previsao.mesesIniciais[5]").value(10000.00))
                .andExpect(jsonPath("$.previsao.mesesAtuais[5]").value(12000.00))
                .andExpect(jsonPath("$.revisoes[0].numero").value(1))
                .andExpect(jsonPath("$.revisoes[0].meses[3]").value(12000.00))
                .andExpect(jsonPath("$.revisoes[0].valorAnterior").value(120000.00))
                .andExpect(jsonPath("$.revisoes[0].diferenca").value(18000.00));

        // revisão com data anterior à última é recusada
        mvc.perform(post("/api/v1/previsoes-receita/" + id + "/revisoes").with(gestor())
                        .contentType(MediaType.APPLICATION_JSON).content(revisao("2026-03-01", meses("1"), "Erro")))
                .andExpect(status().isUnprocessableContent());
        // fora do exercício também
        mvc.perform(post("/api/v1/previsoes-receita/" + id + "/revisoes").with(gestor())
                        .contentType(MediaType.APPLICATION_JSON).content(revisao("2025-12-31", meses("1"), "Erro")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("A data da revisão deve estar dentro do exercício de 2026."));

        mvc.perform(post("/api/v1/previsoes-receita/" + id + "/revisoes").with(gestor())
                        .contentType(MediaType.APPLICATION_JSON).content(revisao("2026-08-20", mesesRevisados("11000"), "Queda dos juros")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.revisoes.length()").value(2))
                .andExpect(jsonPath("$.revisoes[1].numero").value(2))
                .andExpect(jsonPath("$.revisoes[1].valorAnterior").value(138000.00))
                .andExpect(jsonPath("$.revisoes[1].diferenca").value(-9000.00));

        mvc.perform(get("/api/v1/previsoes-receita/" + id).with(consulta()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.previsao.valorInicial").value(120000.00))
                .andExpect(jsonPath("$.previsao.valorAtual").value(129000.00))
                .andExpect(jsonPath("$.revisoes[0].justificativa").value("Reestimativa 1º quadrimestre"));

        mvc.perform(get("/api/v1/previsoes-receita").param("exercicio", "2026").param("unidadeGestoraId", "2")
                        .with(consulta()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itens.length()").value(1))
                .andExpect(jsonPath("$.itens[0].quantidadeRevisoes").value(2))
                .andExpect(jsonPath("$.totalInicial").value(120000.00))
                .andExpect(jsonPath("$.totalAtual").value(129000.00));

        // arrecadado: 33.000 na mesma classificação (em maio) + 500 numa fonte sem previsão
        arrecadar("2026-05-10", 11, "33000", "PRV-1");
        arrecadar("2026-09-10", 13, "500", "PRV-2");

        mvc.perform(get("/api/v1/previsoes-receita/comparativo").param("exercicio", "2026")
                        .param("unidadeGestoraId", "2").param("ate", "2026-12-31").with(consulta()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.linhas.length()").value(2))
                .andExpect(jsonPath("$.linhas[0].previstoInicial").value(120000.00))
                .andExpect(jsonPath("$.linhas[0].previstoAtualizado").value(129000.00))
                .andExpect(jsonPath("$.linhas[0].realizado").value(33000.00))
                .andExpect(jsonPath("$.linhas[0].diferenca").value(-96000.00))
                .andExpect(jsonPath("$.linhas[0].percentualRealizado").value(25.58))
                .andExpect(jsonPath("$.linhas[1].previstoAtualizado").value(0))
                .andExpect(jsonPath("$.linhas[1].realizado").value(500.00))
                .andExpect(jsonPath("$.totalRealizado").value(33500.00));

        // posição em 30/06: vale a 1ª revisão (138.000) e só o crédito de maio
        mvc.perform(get("/api/v1/previsoes-receita/comparativo").param("exercicio", "2026")
                        .param("unidadeGestoraId", "2").param("ate", "2026-06-30").with(consulta()))
                .andExpect(jsonPath("$.linhas.length()").value(1))
                .andExpect(jsonPath("$.linhas[0].previstoAtualizado").value(138000.00))
                .andExpect(jsonPath("$.totalRealizado").value(33000.00))
                .andExpect(jsonPath("$.percentualRealizado").value(23.91));

        // mês a mês, só a fonte com previsão: maio previsto 11.000 (2ª revisão), realizado 33.000
        mvc.perform(get("/api/v1/previsoes-receita/comparativo-mensal").param("exercicio", "2026")
                        .param("unidadeGestoraId", "2").param("fonteId", "11").param("ate", "2026-12-31")
                        .with(consulta()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.meses.length()").value(12))
                .andExpect(jsonPath("$.meses[4].mes").value(5))
                .andExpect(jsonPath("$.meses[4].previstoInicial").value(10000.00))
                .andExpect(jsonPath("$.meses[4].previstoAtualizado").value(11000.00))
                .andExpect(jsonPath("$.meses[4].realizado").value(33000.00))
                .andExpect(jsonPath("$.meses[4].diferenca").value(22000.00))
                .andExpect(jsonPath("$.meses[4].previstoAcumulado").value(52000.00))
                .andExpect(jsonPath("$.meses[11].previstoAcumulado").value(129000.00));
    }

    @Test
    void validaCampos() throws Exception {
        mvc.perform(post("/api/v1/previsoes-receita").with(gestor())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"valoresMensais\":[1,2]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.exercicio").value("Informe o exercício"))
                .andExpect(jsonPath("$.campos.valoresMensais").value("Informe os valores dos 12 meses"));
        mvc.perform(post("/api/v1/previsoes-receita/999999/revisoes").with(gestor())
                        .contentType(MediaType.APPLICATION_JSON).content(revisao("2026-01-10", meses("1"), "x")))
                .andExpect(status().isNotFound());
    }

    static RequestPostProcessor administrador() {
        return jwt().jwt(j -> j.subject("admin.teste")).authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR"));
    }

    @Test
    void mesFechadoTravaValoresERevisoes() throws Exception {
        // exercício 2025 (passado), só nesta classe de teste
        mvc.perform(put("/api/v1/meses-receita/2025/1").with(gestor())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"fechado\":true}"))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/v1/meses-receita/2025/1").with(administrador())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"fechado\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].fechado").value(true))
                .andExpect(jsonPath("$[0].alteradoPor").value("admin.teste"))
                .andExpect(jsonPath("$[1].fechado").value(false));

        // janeiro fechado não recebe valor na LOA
        mvc.perform(post("/api/v1/previsoes-receita").with(gestor())
                        .contentType(MediaType.APPLICATION_JSON).content(previsao(2025, 12, meses("100"))))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("O mês de janeiro de 2025 está fechado e não pode receber valor."));
        String resposta = mvc.perform(post("/api/v1/previsoes-receita").with(gestor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(previsao(2025, 12, "[0,100,100,100,100,100,100,100,100,100,100,100]")))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        int id = JsonPath.read(resposta, "$.id");

        // fecha fevereiro: revisão não pode mudar fevereiro nem ter data em fevereiro
        mvc.perform(put("/api/v1/meses-receita/2025/2").with(administrador())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"fechado\":true}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/previsoes-receita/" + id + "/revisoes").with(gestor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(revisao("2025-03-10", "[0,999,200,100,100,100,100,100,100,100,100,100]", "x")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("O mês de fevereiro está fechado e o valor dele não pode mudar."));
        mvc.perform(post("/api/v1/previsoes-receita/" + id + "/revisoes").with(gestor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(revisao("2025-02-10", "[0,100,200,100,100,100,100,100,100,100,100,100]", "x")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("O mês de fevereiro está fechado. A revisão deve ter data num mês aberto."));
        mvc.perform(post("/api/v1/previsoes-receita/" + id + "/revisoes").with(gestor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(revisao("2025-03-10", "[0,100,200,100,100,100,100,100,100,100,100,100]", "Ajuste de março")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.previsao.valorAtual").value(1200.00));

        // o fechamento vale também para a receita arrecadada: lançamento e estorno
        String credito = mvc.perform(post("/api/v1/arrecadacoes").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"unidadeGestoraId":2,"dataCredito":"2025-04-10","naturezaId":2,"fonteId":12,"valor":50,
                                 "tipoDocumento":"PIX","numeroDocumento":"FCH-1"}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        int idCredito = JsonPath.read(credito, "$.id");
        mvc.perform(put("/api/v1/meses-receita/2025/4").with(administrador())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"fechado\":true}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/arrecadacoes").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"unidadeGestoraId":2,"dataCredito":"2025-04-11","naturezaId":2,"fonteId":12,"valor":50,
                                 "tipoDocumento":"PIX","numeroDocumento":"FCH-2"}
                                """))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("O mês de abril de 2025 está fechado. Para mudar, o mês precisa ser reaberto em Fechamento de meses."));
        mvc.perform(post("/api/v1/arrecadacoes/" + idCredito + "/movimentos").with(operador())
                        .contentType(MediaType.APPLICATION_JSON).content(ArrecadacaoApiIT.estorno("2025-04-20", "50", "Teste")))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(put("/api/v1/meses-receita/2025/4").with(administrador())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"fechado\":false,\"motivo\":\"Ajuste\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/arrecadacoes/" + idCredito + "/movimentos").with(operador())
                        .contentType(MediaType.APPLICATION_JSON).content(ArrecadacaoApiIT.estorno("2025-04-20", "50", "Teste")))
                .andExpect(status().isCreated());

        // reabrir janeiro
        mvc.perform(put("/api/v1/meses-receita/2025/1").with(administrador())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"fechado\":false,\"motivo\":\"Ajuste\"}"))
                .andExpect(jsonPath("$[0].fechado").value(false));
        mvc.perform(get("/api/v1/meses-receita").param("exercicio", "2025").with(consulta()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(12))
                .andExpect(jsonPath("$[1].fechado").value(true));
    }

    private void arrecadar(String data, int fonte, String valor, String documento) throws Exception {
        mvc.perform(post("/api/v1/arrecadacoes").with(operador()).contentType(MediaType.APPLICATION_JSON).content("""
                        {"unidadeGestoraId":2,"dataCredito":"%s","naturezaId":2,"fonteId":%d,"valor":%s,
                         "tipoDocumento":"DEPOSITO","numeroDocumento":"%s"}
                        """.formatted(data, fonte, valor, documento)))
                .andExpect(status().isCreated());
    }
}
