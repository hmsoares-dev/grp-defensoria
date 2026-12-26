package br.gov.sp.defensoria.grp;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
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

/** Módulo Tabelas: cadastro de Unidades Gestoras e uso delas nos outros módulos. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ClassificacaoApiIT.Banco.class)
class TabelasApiIT {

    @Autowired
    MockMvc mvc;

    static RequestPostProcessor perfil(String perfil) {
        return jwt().jwt(j -> j.subject(perfil.toLowerCase() + ".tabelas"))
                .authorities(new SimpleGrantedAuthority("ROLE_" + perfil));
    }

    private long incluir(String corpo) throws Exception {
        String json = mvc.perform(post("/api/v1/tabelas/unidades-gestoras").with(perfil("ADMINISTRADOR"))
                        .contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.id")).longValue();
    }

    @Test
    void cadastraEAlteraUnidadeGestora() throws Exception {
        long id = incluir("""
                {"codigo":"429001","nome":" Unidade de Teste ","sigla":"ut","cnpj":"12345678000195",
                 "usaReceita":true,"usaOrcamento":false,"usaContratos":true}
                """);

        mvc.perform(get("/api/v1/tabelas/unidades-gestoras").with(perfil("ADMINISTRADOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.codigo == '429001')].nome").value(hasItem("Unidade de Teste")))
                .andExpect(jsonPath("$[?(@.codigo == '429001')].sigla").value(hasItem("UT")))
                .andExpect(jsonPath("$[?(@.codigo == '429001')].usaOrcamento").value(hasItem(false)));

        // Lista para escolher: aparece na Receita, não no Orçamento
        mvc.perform(get("/api/v1/unidades-gestoras?modulo=receita").with(perfil("CONSULTA")))
                .andExpect(jsonPath("$[*].codigo").value(hasItem("429001")));
        mvc.perform(get("/api/v1/unidades-gestoras?modulo=orcamento").with(perfil("CONSULTA")))
                .andExpect(jsonPath("$[*].codigo").value(not(hasItem("429001"))));

        // Desativada: some de todas as listas, mas continua no cadastro
        mvc.perform(put("/api/v1/tabelas/unidades-gestoras/" + id).with(perfil("ADMINISTRADOR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Unidade de Teste","sigla":"UT","cnpj":"","ativa":false,
                                 "usaReceita":true,"usaOrcamento":true,"usaContratos":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigo").value("429001"))
                .andExpect(jsonPath("$.cnpj").doesNotExist())
                .andExpect(jsonPath("$.ativa").value(false));
        mvc.perform(get("/api/v1/unidades-gestoras").with(perfil("CONSULTA")))
                .andExpect(jsonPath("$[*].codigo").value(not(hasItem("429001"))));
    }

    @Test
    void validaCodigoRepetidoECampos() throws Exception {
        mvc.perform(post("/api/v1/tabelas/unidades-gestoras").with(perfil("ADMINISTRADOR"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"codigo":"420101","nome":"Repetida"}
                                """))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Já existe uma Unidade Gestora com o código 420101."));

        mvc.perform(post("/api/v1/tabelas/unidades-gestoras").with(perfil("ADMINISTRADOR"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"codigo":"12","nome":"","cnpj":"123"}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void soAdministradorAcessaAsTabelas() throws Exception {
        mvc.perform(get("/api/v1/tabelas/unidades-gestoras").with(perfil("GESTOR")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/usuario-atual").with(perfil("GESTOR")))
                .andExpect(jsonPath("$.modulos[*].chave").value(not(hasItem("tabelas"))));
        mvc.perform(get("/api/v1/usuario-atual").with(perfil("ADMINISTRADOR")))
                .andExpect(jsonPath("$.modulos[*].chave").value(hasItem("tabelas")));
        mvc.perform(post("/api/v1/tabelas/unidades-gestoras").with(perfil("GESTOR"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"codigo":"429009","nome":"Sem permissão"}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void receitaRecusaUgNaoLiberadaParaOModulo() throws Exception {
        long id = incluir("""
                {"codigo":"429002","nome":"Só contratos","usaReceita":false,"usaOrcamento":false,"usaContratos":true}
                """);
        mvc.perform(post("/api/v1/arrecadacoes").with(perfil("OPERADOR"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"unidadeGestoraId":%d,"dataCredito":"2026-11-10","naturezaId":1,"fonteId":13,"valor":10,
                                 "tipoDocumento":"DEPOSITO","numeroDocumento":"DOC-UG-TAB","historico":"Teste"}
                                """.formatted(id)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(
                        "Unidade Gestora inexistente, inativa ou não liberada para o módulo Receita."));
    }
}
