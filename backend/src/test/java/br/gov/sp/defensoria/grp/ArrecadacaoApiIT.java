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

/** Cadastro, pesquisa e estorno de receita contra um PostgreSQL real. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ClassificacaoApiIT.Banco.class)
class ArrecadacaoApiIT {

    @Autowired
    MockMvc mvc;

    static RequestPostProcessor operador() {
        return jwt().jwt(j -> j.subject("operador.teste"))
                .authorities(new SimpleGrantedAuthority("ROLE_OPERADOR"));
    }

    static RequestPostProcessor consulta() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_CONSULTA"));
    }

    static String receita(String documento, String valor, String data) {
        // UG 1 = 420101, natureza 1 = 1122.01.11, fonte 2 = 002.001.055
        return """
                {"unidadeGestoraId":1,"dataCredito":"%s","naturezaId":1,"fonteId":2,"valor":%s,
                 "tipoDocumento":"DEPOSITO","numeroDocumento":"%s","historico":"Taxa extrajudicial"}
                """.formatted(data, valor, documento);
    }

    @Test
    void cadastraPesquisaEEstorna() throws Exception {
        String resposta = mvc.perform(post("/api/v1/arrecadacoes").with(operador())
                        .contentType(MediaType.APPLICATION_JSON).content(receita("DOC-1", "1500.75", "2026-11-10")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.exercicio").value(2026))
                .andExpect(jsonPath("$.competencia").value(11))
                .andExpect(jsonPath("$.situacao").value("REGISTRADA"))
                .andExpect(jsonPath("$.criadoPor").value("operador.teste"))
                .andReturn().getResponse().getContentAsString();
        int id = JsonPath.read(resposta, "$.id");

        // documento repetido na mesma UG é recusado
        mvc.perform(post("/api/v1/arrecadacoes").with(operador())
                        .contentType(MediaType.APPLICATION_JSON).content(receita("DOC-1", "10", "2026-11-11")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Já existe receita lançada nesta UG com o documento DOC-1."));

        mvc.perform(get("/api/v1/arrecadacoes").param("unidadeGestoraId", "1")
                        .param("inicio", "2026-11-01").param("fim", "2026-11-30").with(consulta()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.totalValor").value(1500.75))
                .andExpect(jsonPath("$.itens[0].natureza.codigo").value("1122.01.11"));

        mvc.perform(post("/api/v1/arrecadacoes/" + id + "/estorno").with(operador())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"Lançado em duplicidade\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("ESTORNADA"))
                .andExpect(jsonPath("$.estornadoPor").value("operador.teste"));

        // estornada não entra no total e libera o documento
        mvc.perform(get("/api/v1/arrecadacoes").param("inicio", "2026-11-01").param("fim", "2026-11-30").with(consulta()))
                .andExpect(jsonPath("$.totalValor").value(0));
        mvc.perform(post("/api/v1/arrecadacoes").with(operador())
                        .contentType(MediaType.APPLICATION_JSON).content(receita("DOC-1", "1500.75", "2026-11-10")))
                .andExpect(status().isCreated());
    }

    @Test
    void validaCamposObrigatorios() throws Exception {
        mvc.perform(post("/api/v1/arrecadacoes").with(operador())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"valor\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.unidadeGestoraId").value("Informe a Unidade Gestora"))
                .andExpect(jsonPath("$.campos.valor").value("O valor deve ser maior que zero"));
    }

    @Test
    void recusaDataFutura() throws Exception {
        mvc.perform(post("/api/v1/arrecadacoes").with(operador())
                        .contentType(MediaType.APPLICATION_JSON).content(receita("DOC-F", "10", "2099-01-01")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("A data do crédito não pode ser futura."));
    }

    @Test
    void perfilConsultaNaoCadastra() throws Exception {
        mvc.perform(post("/api/v1/arrecadacoes").with(consulta())
                        .contentType(MediaType.APPLICATION_JSON).content(receita("DOC-C", "10", "2026-11-10")))
                .andExpect(status().isForbidden());
    }

    @Test
    void listaUnidadesGestoras() throws Exception {
        mvc.perform(get("/api/v1/unidades-gestoras").with(consulta()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[2].codigo").value("420101"));
    }
}
