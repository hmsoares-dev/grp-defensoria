package br.gov.sp.defensoria.grp;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Módulo Perfis de acesso: perfis padrão, perfis personalizados com três níveis por módulo/tarefa,
 * usuários com perfis e o efeito disso no que cada um pode fazer na API.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ClassificacaoApiIT.Banco.class)
class PerfisApiIT {

    @Autowired
    MockMvc mvc;

    static RequestPostProcessor administrador() {
        return jwt().jwt(j -> j.subject("admin.perfis")).authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR"));
    }

    static RequestPostProcessor gestor() {
        return jwt().jwt(j -> j.subject("gestor.perfis")).authorities(new SimpleGrantedAuthority("ROLE_GESTOR"));
    }

    /** Usuário do AD sem papel no token: o acesso vem só dos perfis dados a ele no GRP. */
    static RequestPostProcessor login(String login) {
        return jwt().jwt(j -> j.subject(login));
    }

    private ResultActions enviar(MockHttpServletRequestBuilder r, RequestPostProcessor quem, String corpo) throws Exception {
        return mvc.perform(r.with(quem).contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    private long idDoPerfil(String nome) throws Exception {
        String json = mvc.perform(get("/api/v1/perfis").with(administrador())).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> lista = JsonPath.read(json, "$[?(@.nome == '" + nome + "')]");
        return ((Number) lista.getFirst().get("id")).longValue();
    }

    private long criarPerfil(String corpo) throws Exception {
        String json = enviar(post("/api/v1/perfis"), administrador(), corpo).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.id")).longValue();
    }

    private long criarUsuario(String login, long... perfis) throws Exception {
        String ids = String.join(",", java.util.Arrays.stream(perfis).mapToObj(String::valueOf).toList());
        String json = enviar(post("/api/v1/usuarios"), administrador(),
                "{\"login\":\"%s\",\"nome\":\"Usuário %s\",\"perfis\":[%s]}".formatted(login, login, ids))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.id")).longValue();
    }

    @Test
    void perfisPadraoECatalogoDeModulosETarefas() throws Exception {
        mvc.perform(get("/api/v1/perfis").with(administrador()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nome").value("Administrador"))
                .andExpect(jsonPath("$[0].acessoTotal").value(true))
                .andExpect(jsonPath("$[0].acessos.perfis").value("COMPLETO"))
                .andExpect(jsonPath("$[?(@.nome == 'Consulta')].acessos.contratos", contains("CONSULTA")))
                .andExpect(jsonPath("$[?(@.nome == 'Operador de Contratos')].acessos.contratos", contains("COMPLETO")))
                .andExpect(jsonPath("$[?(@.nome == 'Operador de Contratos')].acessos.receita").isEmpty());
        mvc.perform(get("/api/v1/acesso/areas").with(administrador()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.niveis[*].nome", contains("Apenas consulta", "Consulta, inclusão e alteração", "Acesso completo")))
                .andExpect(jsonPath("$.areas[?(@.chave == 'receita.exclusao')].modulo", contains("receita")));
        // só quem tem acesso ao módulo Perfis vê e altera perfis
        mvc.perform(get("/api/v1/perfis").with(gestor())).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/usuarios").with(gestor())).andExpect(status().isForbidden());
    }

    @Test
    void operadorDeContratosSoVeContratosComAcessoCompleto() throws Exception {
        criarUsuario("joao.contratos", idDoPerfil("Operador de Contratos"));
        mvc.perform(get("/api/v1/usuario-atual").with(login("joao.contratos")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.perfis", contains("Operador de Contratos")))
                .andExpect(jsonPath("$.modulos[*].chave", contains("contratos")))
                .andExpect(jsonPath("$.acessos.contratos").value("COMPLETO"));
        mvc.perform(get("/api/v1/contratos").with(login("joao.contratos"))).andExpect(status().isOk());
        // exclui dentro de Contratos (aditivo inexistente: 404, não 403)
        mvc.perform(delete("/api/v1/aditivos/999999").with(login("joao.contratos"))).andExpect(status().isNotFound());
        // não vê outros módulos nem o módulo Tabelas
        mvc.perform(get("/api/v1/arrecadacoes").with(login("joao.contratos"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/frota/painel").with(login("joao.contratos"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/tabelas/unidades-gestoras").with(login("joao.contratos"))).andExpect(status().isForbidden());
        // mas usa as listas de escolha (UGs) e consulta o orçamento para escolher dotações
        mvc.perform(get("/api/v1/unidades-gestoras").with(login("joao.contratos"))).andExpect(status().isOk());
        mvc.perform(get("/api/v1/loas").with(login("joao.contratos"))).andExpect(status().isOk());
        mvc.perform(post("/api/v1/loas").with(login("joao.contratos")).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void tresNiveisPorModuloETarefa() throws Exception {
        long perfil = criarPerfil("""
                {"nome":"Contratos sem excluir","descricao":"teste","acessos":
                 {"contratos":"EDICAO","receita":"COMPLETO","frota":"CONSULTA"}}
                """);
        criarUsuario("maria.niveis", perfil);
        RequestPostProcessor maria = login("maria.niveis");
        // consulta, inclusão e alteração: inclui (a validação responde, não o bloqueio), mas não exclui
        enviar(post("/api/v1/fornecedores"), maria, "{}").andExpect(status().isBadRequest());
        mvc.perform(delete("/api/v1/aditivos/999999").with(maria)).andExpect(status().isForbidden());
        // apenas consulta
        mvc.perform(get("/api/v1/frota/painel").with(maria)).andExpect(status().isOk());
        enviar(post("/api/v1/frota/manutencoes"), maria, "{}").andExpect(status().isForbidden());
        // acesso completo à Receita não inclui as tarefas da Receita (exclusão e fechamento de meses)
        mvc.perform(get("/api/v1/arrecadacoes").with(maria)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/arrecadacoes/exclusoes").with(maria)).andExpect(status().isForbidden());
        enviar(put("/api/v1/meses-receita/2026/1"), maria, "{\"fechado\":true}").andExpect(status().isForbidden());

        // dando a tarefa "Exclusão de lançamentos" só para consulta: vê o histórico, mas não exclui
        enviar(put("/api/v1/perfis/" + perfil), administrador(), """
                {"nome":"Contratos sem excluir","acessos":
                 {"contratos":"EDICAO","receita":"COMPLETO","receita.exclusao":"CONSULTA"}}
                """).andExpect(status().isOk()).andExpect(jsonPath("$.usuarios").value(1));
        mvc.perform(get("/api/v1/arrecadacoes/exclusoes").with(maria)).andExpect(status().isOk());
        enviar(post("/api/v1/arrecadacoes/999999/exclusao"), maria, "{\"motivo\":\"x\"}").andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/frota/painel").with(maria)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/usuario-atual").with(maria))
                .andExpect(jsonPath("$.modulos[*].chave", contains("receita", "contratos")));
    }

    @Test
    void vale_o_maior_nivel_entre_os_perfis_e_usuario_inativo_nao_acessa() throws Exception {
        long consulta = idDoPerfil("Consulta");
        long opContratos = idDoPerfil("Operador de Contratos");
        long id = criarUsuario("ana.dois.perfis", consulta, opContratos);
        mvc.perform(get("/api/v1/usuario-atual").with(login("ana.dois.perfis")))
                .andExpect(jsonPath("$.acessos.contratos").value("COMPLETO"))
                .andExpect(jsonPath("$.acessos.receita").value("CONSULTA"));
        enviar(post("/api/v1/arrecadacoes"), login("ana.dois.perfis"), "{}").andExpect(status().isForbidden());

        enviar(put("/api/v1/usuarios/" + id), administrador(),
                "{\"nome\":\"Ana\",\"ativo\":false,\"perfis\":[%d,%d]}".formatted(consulta, opContratos))
                .andExpect(status().isOk()).andExpect(jsonPath("$.ativo").value(false));
        mvc.perform(get("/api/v1/contratos").with(login("ana.dois.perfis"))).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/usuario-atual").with(login("ana.dois.perfis")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.modulos").isEmpty());
        // login sem cadastro e sem papel: nenhum acesso
        mvc.perform(get("/api/v1/contratos").with(login("ninguem.cadastrado"))).andExpect(status().isForbidden());
    }

    @Test
    void regrasDoCadastroDePerfisEUsuarios() throws Exception {
        long admin = idDoPerfil("Administrador");
        enviar(put("/api/v1/perfis/" + admin), administrador(), "{\"nome\":\"Administrador\",\"acessos\":{\"receita\":\"CONSULTA\"}}")
                .andExpect(status().isUnprocessableContent());
        mvc.perform(delete("/api/v1/perfis/" + admin).with(administrador())).andExpect(status().isUnprocessableContent());
        enviar(post("/api/v1/perfis"), administrador(), "{\"nome\":\"consulta\",\"acessos\":{\"receita\":\"CONSULTA\"}}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Já existe um perfil com o nome Consulta."));
        enviar(post("/api/v1/perfis"), administrador(), "{\"nome\":\"Vazio\",\"acessos\":{}}")
                .andExpect(status().isUnprocessableContent());
        enviar(post("/api/v1/perfis"), administrador(), "{\"nome\":\"Errado\",\"acessos\":{\"xyz\":\"CONSULTA\"}}")
                .andExpect(status().isUnprocessableContent());

        long perfil = criarPerfil("{\"nome\":\"Temporário\",\"acessos\":{\"obras\":\"CONSULTA\"}}");
        long usuario = criarUsuario("temp.usuario", perfil);
        enviar(post("/api/v1/usuarios"), administrador(), "{\"login\":\"TEMP.usuario\",\"nome\":\"x\",\"perfis\":[]}")
                .andExpect(status().isUnprocessableContent());
        mvc.perform(delete("/api/v1/perfis/" + perfil).with(administrador()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Este perfil está com 1 usuário. Tire o perfil dos usuários antes de excluir."));
        mvc.perform(get("/api/v1/usuarios").with(administrador()))
                .andExpect(jsonPath("$[*].login", hasItem("temp.usuario")));
        mvc.perform(delete("/api/v1/usuarios/" + usuario).with(administrador())).andExpect(status().isNoContent());
        mvc.perform(delete("/api/v1/perfis/" + perfil).with(administrador())).andExpect(status().isNoContent());
    }
}
