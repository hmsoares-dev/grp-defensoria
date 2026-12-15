package br.gov.sp.defensoria.grp;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
    static String previsao(int fonte, String valor) {
        return """
                {"unidadeGestoraId":2,"exercicio":2026,"naturezaId":2,"fonteId":%d,"valorInicial":%s,
                 "atoLoa":"Lei 18.000/2025"}
                """.formatted(fonte, valor);
    }

    static String revisao(String data, String valor, String justificativa) {
        return """
                {"dataRevisao":"%s","valorRevisado":%s,"ato":"Decreto 1/2026","justificativa":"%s"}
                """.formatted(data, valor, justificativa);
    }

    @Test
    void incluiPrevisaoRevisaGuardandoHistoricoECompara() throws Exception {
        String resposta = mvc.perform(post("/api/v1/previsoes-receita").with(gestor())
                        .contentType(MediaType.APPLICATION_JSON).content(previsao(1, "100000.00")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.valorInicial").value(100000.00))
                .andExpect(jsonPath("$.valorAtual").value(100000.00))
                .andExpect(jsonPath("$.quantidadeRevisoes").value(0))
                .andExpect(jsonPath("$.criadoPor").value("gestor.teste"))
                .andReturn().getResponse().getContentAsString();
        int id = JsonPath.read(resposta, "$.id");

        // a mesma UG + exercício + natureza + fonte não pode ter duas previsões iniciais
        mvc.perform(post("/api/v1/previsoes-receita").with(gestor())
                        .contentType(MediaType.APPLICATION_JSON).content(previsao(1, "5")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.startsWith("Já existe previsão de 2026")));

        // operador não inclui previsão nem revisa
        mvc.perform(post("/api/v1/previsoes-receita").with(operador())
                        .contentType(MediaType.APPLICATION_JSON).content(previsao(2, "5")))
                .andExpect(status().isForbidden());

        mvc.perform(post("/api/v1/previsoes-receita/" + id + "/revisoes").with(gestor())
                        .contentType(MediaType.APPLICATION_JSON).content(revisao("2026-04-15", "120000", "Reestimativa 1º quadrimestre")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.previsao.valorInicial").value(100000.00))
                .andExpect(jsonPath("$.previsao.valorAtual").value(120000))
                .andExpect(jsonPath("$.revisoes[0].numero").value(1))
                .andExpect(jsonPath("$.revisoes[0].valorAnterior").value(100000.00))
                .andExpect(jsonPath("$.revisoes[0].diferenca").value(20000.00));

        // revisão com data anterior à última é recusada
        mvc.perform(post("/api/v1/previsoes-receita/" + id + "/revisoes").with(gestor())
                        .contentType(MediaType.APPLICATION_JSON).content(revisao("2026-03-01", "90000", "Erro")))
                .andExpect(status().isUnprocessableContent());
        // fora do exercício também
        mvc.perform(post("/api/v1/previsoes-receita/" + id + "/revisoes").with(gestor())
                        .contentType(MediaType.APPLICATION_JSON).content(revisao("2025-12-31", "90000", "Erro")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("A data da revisão deve estar dentro do exercício de 2026."));

        mvc.perform(post("/api/v1/previsoes-receita/" + id + "/revisoes").with(gestor())
                        .contentType(MediaType.APPLICATION_JSON).content(revisao("2026-08-20", "110000", "Queda dos juros")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.revisoes.length()").value(2))
                .andExpect(jsonPath("$.revisoes[1].numero").value(2))
                .andExpect(jsonPath("$.revisoes[1].valorAnterior").value(120000.00))
                .andExpect(jsonPath("$.revisoes[1].diferenca").value(-10000.00));

        mvc.perform(get("/api/v1/previsoes-receita/" + id).with(consulta()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.previsao.valorInicial").value(100000.00))
                .andExpect(jsonPath("$.previsao.valorAtual").value(110000.00))
                .andExpect(jsonPath("$.revisoes[0].justificativa").value("Reestimativa 1º quadrimestre"));

        mvc.perform(get("/api/v1/previsoes-receita").param("exercicio", "2026").param("unidadeGestoraId", "2")
                        .with(consulta()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itens.length()").value(1))
                .andExpect(jsonPath("$.itens[0].quantidadeRevisoes").value(2))
                .andExpect(jsonPath("$.totalInicial").value(100000.00))
                .andExpect(jsonPath("$.totalAtual").value(110000.00));

        // arrecadado: 33.000 na mesma classificação (em maio) + 500 numa fonte sem previsão
        arrecadar("2026-05-10", 1, "33000", "PRV-1");
        arrecadar("2026-09-10", 2, "500", "PRV-2");

        mvc.perform(get("/api/v1/previsoes-receita/comparativo").param("exercicio", "2026")
                        .param("unidadeGestoraId", "2").param("ate", "2026-12-31").with(consulta()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.linhas.length()").value(2))
                .andExpect(jsonPath("$.linhas[0].previstoInicial").value(100000.00))
                .andExpect(jsonPath("$.linhas[0].previstoAtualizado").value(110000.00))
                .andExpect(jsonPath("$.linhas[0].realizado").value(33000.00))
                .andExpect(jsonPath("$.linhas[0].diferenca").value(-77000.00))
                .andExpect(jsonPath("$.linhas[0].percentualRealizado").value(30.00))
                .andExpect(jsonPath("$.linhas[1].previstoAtualizado").value(0))
                .andExpect(jsonPath("$.linhas[1].realizado").value(500.00))
                .andExpect(jsonPath("$.totalRealizado").value(33500.00));

        // posição em 30/06: vale a 1ª revisão (120.000) e só o crédito de maio
        mvc.perform(get("/api/v1/previsoes-receita/comparativo").param("exercicio", "2026")
                        .param("unidadeGestoraId", "2").param("ate", "2026-06-30").with(consulta()))
                .andExpect(jsonPath("$.linhas.length()").value(1))
                .andExpect(jsonPath("$.linhas[0].previstoAtualizado").value(120000.00))
                .andExpect(jsonPath("$.totalRealizado").value(33000.00))
                .andExpect(jsonPath("$.percentualRealizado").value(27.50));
    }

    @Test
    void validaCampos() throws Exception {
        mvc.perform(post("/api/v1/previsoes-receita").with(gestor())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"valorInicial\":-1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.exercicio").value("Informe o exercício"))
                .andExpect(jsonPath("$.campos.valorInicial").value("O valor não pode ser negativo"));
        mvc.perform(post("/api/v1/previsoes-receita/999999/revisoes").with(gestor())
                        .contentType(MediaType.APPLICATION_JSON).content(revisao("2026-01-10", "1", "x")))
                .andExpect(status().isNotFound());
    }

    private void arrecadar(String data, int fonte, String valor, String documento) throws Exception {
        mvc.perform(post("/api/v1/arrecadacoes").with(operador()).contentType(MediaType.APPLICATION_JSON).content("""
                        {"unidadeGestoraId":2,"dataCredito":"%s","naturezaId":2,"fonteId":%d,"valor":%s,
                         "tipoDocumento":"DEPOSITO","numeroDocumento":"%s"}
                        """.formatted(data, fonte, valor, documento)))
                .andExpect(status().isCreated());
    }
}
