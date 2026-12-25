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

    static RequestPostProcessor administrador() {
        return jwt().jwt(j -> j.subject("admin.teste"))
                .authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR"));
    }

    static RequestPostProcessor gestor() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_GESTOR"));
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

    static String estorno(String data, String valor, String motivo) {
        return "{\"tipo\":\"ESTORNO\",\"data\":\"%s\",\"valor\":%s,\"motivo\":\"%s\"}".formatted(data, valor, motivo);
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
                .andExpect(jsonPath("$.detail").value("Já existe receita lançada nesta UG com o documento DOC-1 em 2026."));

        mvc.perform(get("/api/v1/arrecadacoes").param("unidadeGestoraId", "1")
                        .param("inicio", "2026-11-01").param("fim", "2026-11-30").with(consulta()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.totalValor").value(1500.75))
                .andExpect(jsonPath("$.itens[0].natureza.codigo").value("1122.01.11"));

        mvc.perform(post("/api/v1/arrecadacoes/" + id + "/movimentos").with(operador())
                        .contentType(MediaType.APPLICATION_JSON).content(estorno("2026-11-12", "1500.75", "Lançado em duplicidade")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.valorLiquido").value(0))
                .andExpect(jsonPath("$.situacao").value("ESTORNADA"))
                .andExpect(jsonPath("$.estornadoPor").value("operador.teste"));

        // o estorno, do mesmo mês, zera o total e libera o documento
        mvc.perform(get("/api/v1/arrecadacoes").param("inicio", "2026-11-01").param("fim", "2026-11-30").with(consulta()))
                .andExpect(jsonPath("$.totalValor").value(0));
        mvc.perform(post("/api/v1/arrecadacoes").with(operador())
                        .contentType(MediaType.APPLICATION_JSON).content(receita("DOC-1", "1500.75", "2026-11-10")))
                .andExpect(status().isCreated());
    }

    @Test
    void administradorExcluiESoAparecemNoHistorico() throws Exception {
        String resposta = mvc.perform(post("/api/v1/arrecadacoes").with(operador())
                        .contentType(MediaType.APPLICATION_JSON).content(receita("DOC-EX", "321.00", "2026-10-05")))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        int id = JsonPath.read(resposta, "$.id");
        String motivo = "{\"motivo\":\"Lançamento de teste\"}";

        // operador e gestor não podem excluir nem ver o histórico
        mvc.perform(post("/api/v1/arrecadacoes/" + id + "/exclusao").with(operador())
                        .contentType(MediaType.APPLICATION_JSON).content(motivo))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/arrecadacoes/" + id + "/exclusao").with(gestor())
                        .contentType(MediaType.APPLICATION_JSON).content(motivo))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/arrecadacoes/exclusoes").with(gestor()))
                .andExpect(status().isForbidden());

        // motivo obrigatório
        mvc.perform(post("/api/v1/arrecadacoes/" + id + "/exclusao").with(administrador())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\" \"}"))
                .andExpect(status().isBadRequest());

        mvc.perform(post("/api/v1/arrecadacoes/" + id + "/exclusao").with(administrador())
                        .contentType(MediaType.APPLICATION_JSON).content(motivo))
                .andExpect(status().isNoContent());

        // some da pesquisa, do total e da consulta por id
        mvc.perform(get("/api/v1/arrecadacoes").param("inicio", "2026-10-01").param("fim", "2026-10-31").with(consulta()))
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.totalValor").value(0));
        mvc.perform(get("/api/v1/arrecadacoes").param("situacao", "EXCLUIDA").with(consulta()))
                .andExpect(jsonPath("$.total").value(0));
        mvc.perform(get("/api/v1/arrecadacoes/" + id).with(consulta()))
                .andExpect(status().isNotFound());

        // fica no histórico, com os dados originais e quem excluiu (o mais recente primeiro; o banco é
        // compartilhado com outros testes, como o da auditoria, que também excluem lançamentos)
        mvc.perform(get("/api/v1/arrecadacoes/exclusoes").with(administrador()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(org.hamcrest.Matchers.greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.itens[0].lancamento.id").value(id))
                .andExpect(jsonPath("$.itens[0].lancamento.valor").value(321.00))
                .andExpect(jsonPath("$.itens[0].lancamento.numeroDocumento").value("DOC-EX"))
                .andExpect(jsonPath("$.itens[0].situacaoAnterior").value("REGISTRADA"))
                .andExpect(jsonPath("$.itens[0].excluidoPor").value("admin.teste"))
                .andExpect(jsonPath("$.itens[0].motivo").value("Lançamento de teste"));

        // não exclui de novo, não estorna, e o documento pode ser lançado outra vez
        mvc.perform(post("/api/v1/arrecadacoes/" + id + "/exclusao").with(administrador())
                        .contentType(MediaType.APPLICATION_JSON).content(motivo))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/arrecadacoes/" + id + "/movimentos").with(operador())
                        .contentType(MediaType.APPLICATION_JSON).content(estorno("2026-10-06", "321.00", "x")))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/arrecadacoes").with(operador())
                        .contentType(MediaType.APPLICATION_JSON).content(receita("DOC-EX", "321.00", "2026-10-05")))
                .andExpect(status().isCreated());
    }

    @Test
    void informaPerfisDoUsuario() throws Exception {
        mvc.perform(get("/api/v1/usuario-atual").with(administrador()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.login").value("admin.teste"))
                .andExpect(jsonPath("$.perfis[0]").value("Administrador"))
                .andExpect(jsonPath("$.acessos['receita.exclusao']").value("COMPLETO"))
                .andExpect(jsonPath("$.acessos.perfis").value("COMPLETO"));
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
                // as 3 UGs da carga inicial (outros testes podem cadastrar mais pelo módulo Tabelas)
                .andExpect(jsonPath("$[?(@.codigo == '420030')].sigla").value(org.hamcrest.Matchers.contains("FAJ")))
                .andExpect(jsonPath("$[?(@.codigo == '420031')].sigla").value(org.hamcrest.Matchers.contains("EDEPE")))
                .andExpect(jsonPath("$[?(@.codigo == '420101')].sigla").value(org.hamcrest.Matchers.contains("DPG")));
    }
}
