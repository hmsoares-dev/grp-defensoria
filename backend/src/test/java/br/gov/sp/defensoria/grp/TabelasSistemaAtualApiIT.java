package br.gov.sp.defensoria.grp;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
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

/** Tabelas replicadas do sistema atual no módulo Tabelas (só Administrador). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ClassificacaoApiIT.Banco.class)
class TabelasSistemaAtualApiIT {

    @Autowired
    MockMvc mvc;

    static RequestPostProcessor perfil(String perfil) {
        return jwt().jwt(j -> j.subject(perfil.toLowerCase() + ".tabelas2"))
                .authorities(new SimpleGrantedAuthority("ROLE_" + perfil));
    }

    static final RequestPostProcessor ADMIN = perfil("ADMINISTRADOR");

    private String enviar(String caminho, String corpo) throws Exception {
        return mvc.perform(post(caminho).with(ADMIN).contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
    }

    private long id(String json) {
        return ((Number) JsonPath.read(json, "$.id")).longValue();
    }

    private long item(String tipo, String descricao) throws Exception {
        String json = mvc.perform(get("/api/v1/tabelas/itens").param("tipo", tipo).with(ADMIN))
                .andReturn().getResponse().getContentAsString();
        List<Number> ids = JsonPath.read(json, "$[?(@.descricao == '" + descricao + "')].id");
        return ids.getFirst().longValue();
    }

    @Test
    void cargaInicialTemModulosStatusTiposDeContaEFiltros() throws Exception {
        mvc.perform(get("/api/v1/tabelas/itens").param("tipo", "MODULO").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].descricao").value(hasItems("Contrato", "Parceria", "Registro de Preço")));
        mvc.perform(get("/api/v1/tabelas/itens").param("tipo", "STATUS").with(ADMIN))
                .andExpect(jsonPath("$[*].descricao").value(hasItems("Em execução", "Rescindido")));
        mvc.perform(get("/api/v1/tabelas/itens").param("tipo", "TIPO_CONTA").with(ADMIN))
                .andExpect(jsonPath("$[*].descricao").value(hasItems("Despesa", "Receita")));
        mvc.perform(get("/api/v1/tabelas/filtros-receita").with(ADMIN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].nome").value(hasItems("Arrecadação FAJ", "EDEPE", "Tesouro")))
                .andExpect(jsonPath("$[?(@.nome == 'Tesouro')].pares[*].fonteCodigo").value(hasItems("001.001.001", "1.500.10")));
    }

    @Test
    void tabelaSimplesIncluiAlteraEValida() throws Exception {
        long setor = id(enviar("/api/v1/tabelas/itens", """
                {"tipo":"SETOR_PARCERIA","codigo":" ab1 ","descricao":" Assistência social "}
                """));
        mvc.perform(post("/api/v1/tabelas/itens").with(ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"SETOR_PARCERIA\",\"descricao\":\"assistência SOCIAL\"}"))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(put("/api/v1/tabelas/itens/" + setor).with(ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codigo\":\"\",\"descricao\":\"Assistência social\",\"ativo\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigo").doesNotExist())
                .andExpect(jsonPath("$.ativo").value(false));

        // Status exige o módulo
        mvc.perform(post("/api/v1/tabelas/itens").with(ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"STATUS\",\"descricao\":\"Vigente\"}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Informe o módulo do status."));
        long parceria = item("MODULO", "Parceria");
        enviar("/api/v1/tabelas/itens", "{\"tipo\":\"STATUS\",\"descricao\":\"Vigente\",\"moduloId\":%d}".formatted(parceria));
    }

    @Test
    void contaPeriodoEAssinaturaDeAr() throws Exception {
        long receita = item("TIPO_CONTA", "Receita");
        long conta = id(enviar("/api/v1/tabelas/contas", """
                {"codigo":"4.1.1","dados":{"descricao":"Receita de taxas","tipoContaId":%d,"inicio":"2026-01-01"}}
                """.formatted(receita)));
        mvc.perform(post("/api/v1/tabelas/contas").with(ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"codigo":"4.1.1","dados":{"descricao":"Repetida","tipoContaId":%d,"inicio":"2026-01-01"}}
                                """.formatted(receita)))
                .andExpect(status().isUnprocessableContent());
        enviar("/api/v1/tabelas/contas", """
                {"codigo":"4.1.2","dados":{"descricao":"Nova taxa","tipoContaId":%d,"contaSubstituidaId":%d,
                 "inicio":"2027-01-01","observacao":"Substitui a 4.1.1"}}
                """.formatted(receita, conta));
        mvc.perform(get("/api/v1/tabelas/contas").with(ADMIN))
                .andExpect(jsonPath("$[?(@.codigo == '4.1.2')].contaSubstituida").value(hasItem("4.1.1")))
                .andExpect(jsonPath("$[?(@.codigo == '4.1.2')].tipoConta").value(hasItem("Receita")));

        long contrato = item("MODULO", "Contrato");
        enviar("/api/v1/tabelas/periodos-vigencia", """
                {"moduloId":%d,"diasDe":0,"diasAte":30,"emails":"Contratos@defensoria.sp.def.br; cti@defensoria.sp.def.br"}
                """.formatted(contrato));
        mvc.perform(post("/api/v1/tabelas/periodos-vigencia").with(ADMIN).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"moduloId\":%d,\"diasDe\":60,\"diasAte\":30,\"emails\":\"a@b.br\"}".formatted(contrato)))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(get("/api/v1/tabelas/periodos-vigencia").with(ADMIN))
                .andExpect(jsonPath("$[0].emails[0]").value("contratos@defensoria.sp.def.br"))
                .andExpect(jsonPath("$[0].modulo").value("Contrato"));

        String ugs = mvc.perform(get("/api/v1/unidades-gestoras").with(ADMIN)).andReturn().getResponse().getContentAsString();
        long ug = ((List<Number>) JsonPath.read(ugs, "$[?(@.codigo == '420101')].id")).getFirst().longValue();
        long assinante = id(enviar("/api/v1/tabelas/assinantes-ar", """
                {"unidadeGestoraId":%d,"nome":"Maria Souza","cargo":"Coordenadora Geral de Administração","inicio":"2026-01-01"}
                """.formatted(ug)));
        enviar("/api/v1/tabelas/substituicoes-ar", """
                {"assinanteId":%d,"nome":"João Lima","cargo":"Diretor","inicio":"2026-07-01","fim":"2026-07-30","motivo":"Férias"}
                """.formatted(assinante));
        mvc.perform(get("/api/v1/tabelas/substituicoes-ar").with(ADMIN))
                .andExpect(jsonPath("$[0].assinante").value("Maria Souza"))
                .andExpect(jsonPath("$[0].unidadeGestora").value("420101 - DPG"));
    }

    @Test
    void soAdministradorAcessa() throws Exception {
        mvc.perform(get("/api/v1/tabelas/itens").param("tipo", "MODULO").with(perfil("GESTOR")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/tabelas/filtros-receita").with(perfil("GESTOR")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/tabelas/contas").with(perfil("GESTOR")).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }
}
