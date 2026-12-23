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
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Módulo de Orçamento: LOA completa (lei, despesa fixada, resumo com a receita estimada). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ClassificacaoApiIT.Banco.class)
class OrcamentoLoaApiIT {

    @Autowired
    MockMvc mvc;

    static RequestPostProcessor gestor() {
        return jwt().jwt(j -> j.subject("gestor.teste")).authorities(new SimpleGrantedAuthority("ROLE_GESTOR"));
    }

    static RequestPostProcessor administrador() {
        return jwt().jwt(j -> j.subject("admin.teste")).authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR"));
    }

    static RequestPostProcessor operador() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_OPERADOR"));
    }

    private long idClassificacao(String tipo, String codigo) throws Exception {
        String json = mvc.perform(get("/api/v1/classificacoes-despesa").param("tipo", tipo).with(operador()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Integer> ids = JsonPath.read(json, "$[?(@.codigo == '" + codigo + "')].id");
        return ids.getFirst();
    }

    private long incluirClassificacao(String tipo, String codigo, String descricao) throws Exception {
        String json = mvc.perform(post("/api/v1/classificacoes-despesa").with(administrador())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tipo":"%s","codigo":"%s","descricao":"%s"}
                                """.formatted(tipo, codigo, descricao)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Integer) JsonPath.read(json, "$.id")).longValue();
    }

    @Test
    void classificacoesTemCargaInicialEValidamCodigo() throws Exception {
        mvc.perform(get("/api/v1/classificacoes-despesa").param("tipo", "SUBFUNCAO").with(operador()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.codigo == '092')].descricao").value("REPRESENTAÇÃO JUDICIAL E EXTRAJUDICIAL"));

        mvc.perform(post("/api/v1/classificacoes-despesa").with(administrador()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tipo":"NATUREZA","codigo":"33903","descricao":"Errada"}
                                """))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Código de natureza da despesa inválido. Use o formato 0.0.00.00."));

        mvc.perform(post("/api/v1/classificacoes-despesa").with(gestor()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"tipo":"PROGRAMA","codigo":"9990","descricao":"Sem permissão"}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void cadastraLoaComDespesaFixadaResumoEPublicacao() throws Exception {
        int ano = 2031;
        // Receita estimada na LOA (módulo de Receita): EDEPE (UG 3), fonte 1, 12 x 5.000 = 60.000
        mvc.perform(post("/api/v1/previsoes-receita").with(gestor()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"unidadeGestoraId":3,"exercicio":%d,"naturezaId":1,"fonteId":1,
                                 "valoresMensais":[5000,5000,5000,5000,5000,5000,5000,5000,5000,5000,5000,5000]}
                                """.formatted(ano)))
                .andExpect(status().isCreated());

        mvc.perform(post("/api/v1/loas").with(gestor()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"exercicio":%d,"numeroLei":"18.123"}
                                """.formatted(ano)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.situacao").value("EM_ELABORACAO"))
                .andExpect(jsonPath("$.despesaFixada").value(0));

        mvc.perform(post("/api/v1/loas").with(gestor()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"exercicio\":%d}".formatted(ano)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Já existe LOA cadastrada para 2031."));

        long funcao = idClassificacao("FUNCAO", "03");
        long subfuncao = idClassificacao("SUBFUNCAO", "128");
        long natureza = idClassificacao("NATUREZA", "3.3.90.39");
        long programa = incluirClassificacao("PROGRAMA", "4801", "Programa de teste");
        long acao = incluirClassificacao("ACAO", "5801", "Ação de teste");

        String dotacao = """
                {"unidadeGestoraId":3,"funcaoId":%d,"subfuncaoId":%d,"programaId":%d,"acaoId":%d,
                 "naturezaId":%d,"fonteId":1,"valor":%s}
                """;
        String criada = mvc.perform(post("/api/v1/loas/{a}/dotacoes", ano).with(gestor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(dotacao.formatted(funcao, subfuncao, programa, acao, natureza, "45000")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.programaTrabalho").value("03.128.4801.5801"))
                .andExpect(jsonPath("$.fonte.codigo").value("001.001.001"))
                .andReturn().getResponse().getContentAsString();
        int idDotacao = JsonPath.read(criada, "$.id");

        // mesma combinação: recusa
        mvc.perform(post("/api/v1/loas/{a}/dotacoes", ano).with(gestor()).contentType(MediaType.APPLICATION_JSON)
                        .content(dotacao.formatted(funcao, subfuncao, programa, acao, natureza, "1")))
                .andExpect(status().isUnprocessableContent());

        // função no lugar da subfunção: recusa
        mvc.perform(post("/api/v1/loas/{a}/dotacoes", ano).with(gestor()).contentType(MediaType.APPLICATION_JSON)
                        .content(dotacao.formatted(funcao, funcao, programa, acao, natureza, "1")))
                .andExpect(status().isUnprocessableContent());

        mvc.perform(put("/api/v1/dotacoes/{id}", idDotacao).with(gestor()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"valor\":50000}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valor").value(50000));

        mvc.perform(get("/api/v1/loas/{a}/resumo", ano).with(operador()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.receitaEstimada").value(60000.00))
                .andExpect(jsonPath("$.despesaFixada").value(50000.00))
                .andExpect(jsonPath("$.diferenca").value(10000.00))
                .andExpect(jsonPath("$.porUnidade[0].codigo").value("420031"))
                .andExpect(jsonPath("$.porFonte[0].codigo").value("001.001.001"));

        // Publicar: só Administrador, e exige os dados da lei
        mvc.perform(post("/api/v1/loas/{a}/publicacao", ano).with(gestor())).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/loas/{a}/publicacao", ano).with(administrador()))
                .andExpect(status().isUnprocessableContent());

        mvc.perform(put("/api/v1/loas/{a}", ano).with(gestor()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"numeroLei":"18.123","dataLei":"2030-12-20","dataPublicacao":"2030-12-21"}
                                """))
                .andExpect(status().isOk());

        mvc.perform(post("/api/v1/loas/{a}/publicacao", ano).with(administrador()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("PUBLICADA"))
                .andExpect(jsonPath("$.publicadaPor").value("admin.teste"));

        // Publicada: nada mais muda
        mvc.perform(delete("/api/v1/dotacoes/{id}", idDotacao).with(gestor()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("A LOA de 2031 já foi publicada e não pode mais ser alterada."));
        mvc.perform(put("/api/v1/dotacoes/{id}", idDotacao).with(gestor()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"valor\":1}"))
                .andExpect(status().isUnprocessableContent());

        // Nem a receita estimada: nova previsão inicial só com zero, para depois registrar a revisão
        String previsao = """
                {"unidadeGestoraId":3,"exercicio":%d,"naturezaId":2,"fonteId":1,"valoresMensais":[%s,0,0,0,0,0,0,0,0,0,0,0]}
                """;
        mvc.perform(post("/api/v1/previsoes-receita").with(gestor()).contentType(MediaType.APPLICATION_JSON)
                        .content(previsao.formatted(ano, "10")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.startsWith("A LOA de 2031 já foi publicada")));
        mvc.perform(post("/api/v1/previsoes-receita").with(gestor()).contentType(MediaType.APPLICATION_JSON)
                        .content(previsao.formatted(ano, "0")))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/v1/loas/{a}/resumo", ano).with(operador()))
                .andExpect(jsonPath("$.receitaEstimada").value(60000.00));
    }

    @Test
    void excluiDotacaoEnquantoEmElaboracao() throws Exception {
        int ano = 2032;
        mvc.perform(post("/api/v1/loas").with(gestor()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"exercicio\":%d}".formatted(ano)))
                .andExpect(status().isCreated());
        String criada = mvc.perform(post("/api/v1/loas/{a}/dotacoes", ano).with(gestor())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"unidadeGestoraId":1,"funcaoId":%d,"subfuncaoId":%d,"programaId":%d,"acaoId":%d,
                                 "naturezaId":%d,"fonteId":1,"valor":10}
                                """.formatted(idClassificacao("FUNCAO", "04"), idClassificacao("SUBFUNCAO", "122"),
                                incluirClassificacao("PROGRAMA", "4802", "P2"), incluirClassificacao("ACAO", "5802", "A2"),
                                idClassificacao("NATUREZA", "3.3.90.30"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        int id = JsonPath.read(criada, "$.id");

        mvc.perform(delete("/api/v1/dotacoes/{id}", id).with(gestor())).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/loas/{a}/dotacoes", ano).with(operador()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itens.length()").value(0))
                .andExpect(jsonPath("$.total").value(0));
    }
}
