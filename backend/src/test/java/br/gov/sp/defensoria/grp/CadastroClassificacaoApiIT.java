package br.gov.sp.defensoria.grp;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Inclusão de naturezas de receita e fontes de recurso. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ClassificacaoApiIT.Banco.class)
class CadastroClassificacaoApiIT {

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

    @Test
    void incluiNaturezaERecusaCodigoRepetido() throws Exception {
        String corpo = """
                {"codigo":"9111.22.33","descricao":"Nova taxa de teste","vigenciaInicio":"2027-01-01"}
                """;
        mvc.perform(post("/api/v1/naturezas-receita").with(administrador())
                        .contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.codigo").value("9111.22.33"))
                .andExpect(jsonPath("$.descricao").value("Nova taxa de teste"))
                .andExpect(jsonPath("$.analitica").value(true));

        mvc.perform(post("/api/v1/naturezas-receita").with(administrador())
                        .contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Já existe natureza de receita com o código 9111.22.33."));
    }

    @Test
    void recusaNaturezaComCodigoForaDoFormatoEVigenciaInvertida() throws Exception {
        mvc.perform(post("/api/v1/naturezas-receita").with(administrador()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"codigo":"91","descricao":"","vigenciaInicio":"2027-01-01"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.codigo").value("Use o formato 0000.00.00"))
                .andExpect(jsonPath("$.campos.descricao").value("Informe a descrição"));

        mvc.perform(post("/api/v1/naturezas-receita").with(administrador()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"codigo":"9111.22.44","descricao":"X","vigenciaInicio":"2027-01-01","vigenciaFim":"2026-01-01"}
                                """))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void incluiFonteERecusaCodigoRepetido() throws Exception {
        String corpo = """
                {"codigo":"999.888.777","descricao":"Convênio de teste"}
                """;
        mvc.perform(post("/api/v1/fontes-recurso").with(administrador())
                        .contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.descricao").value("Convênio de teste"))
                .andExpect(jsonPath("$.ativa").value(true));

        mvc.perform(post("/api/v1/fontes-recurso").with(administrador())
                        .contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void soAdministradorIncluiCadastros() throws Exception {
        mvc.perform(post("/api/v1/fontes-recurso").with(gestor()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"codigo":"999.888.665","descricao":"Sem permissão"}
                                """))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/fontes-recurso").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"codigo":"999.888.666","descricao":"Sem permissão"}
                                """))
                .andExpect(status().isForbidden());
    }
}
