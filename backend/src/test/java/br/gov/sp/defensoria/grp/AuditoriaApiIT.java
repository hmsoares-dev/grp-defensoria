package br.gov.sp.defensoria.grp;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Painel de Auditoria Unificada: a trilha é gravada sozinha em inclusões, alterações, estornos e
 * exclusões de qualquer módulo e nas mudanças de perfil; a consulta tem filtros e é só de quem tem
 * acesso à Auditoria (Administrador e perfil Controle Interno e Corregedoria).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ClassificacaoApiIT.Banco.class)
class AuditoriaApiIT {

    @Autowired
    MockMvc mvc;

    static RequestPostProcessor administrador() {
        return jwt().jwt(j -> j.subject("admin.auditoria")).authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR"));
    }

    static RequestPostProcessor operador() {
        return jwt().jwt(j -> j.subject("operador.auditoria")).authorities(new SimpleGrantedAuthority("ROLE_OPERADOR"));
    }

    static RequestPostProcessor controleInterno() {
        return jwt().jwt(j -> j.subject("ci.auditoria")).authorities(new SimpleGrantedAuthority("ROLE_AUDITORIA"));
    }

    static RequestPostProcessor gestor() {
        return jwt().jwt(j -> j.subject("gestor.auditoria")).authorities(new SimpleGrantedAuthority("ROLE_GESTOR"));
    }

    private String enviar(MockHttpServletRequestBuilder r, RequestPostProcessor quem, String corpo, int status)
            throws Exception {
        return mvc.perform(r.with(quem).contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().is(status)).andReturn().getResponse().getContentAsString();
    }

    private int novaReceita(String documento) throws Exception {
        String json = enviar(post("/api/v1/arrecadacoes"), operador(),
                ArrecadacaoApiIT.receita(documento, "250.40", "2026-09-15"), 201);
        return JsonPath.read(json, "$.id");
    }

    @Test
    void estornoEExclusaoDeReceitaFicamNaTrilhaComMotivoEValoresAntesEDepois() throws Exception {
        int id = novaReceita("AUD-1");
        enviar(post("/api/v1/arrecadacoes/" + id + "/movimentos"), operador(),
                ArrecadacaoApiIT.estorno("2026-09-20", "250.40", "Duplicado na auditoria"), 201);

        String json = mvc.perform(get("/api/v1/auditoria/eventos").with(controleInterno())
                        .param("tabela", "receita.arrecadacao").param("registro", String.valueOf(id)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                // mais recente primeiro
                .andExpect(jsonPath("$.itens[0].tipo").value("ESTORNO"))
                .andExpect(jsonPath("$.itens[0].tipoNome").value("Estorno"))
                .andExpect(jsonPath("$.itens[0].usuario").value("operador.auditoria"))
                .andExpect(jsonPath("$.itens[0].modulo").value("receita"))
                .andExpect(jsonPath("$.itens[0].moduloNome").value("Receita"))
                .andExpect(jsonPath("$.itens[0].objeto").value("Receita arrecadada"))
                .andExpect(jsonPath("$.itens[0].motivo").value("Duplicado na auditoria"))
                .andExpect(jsonPath("$.itens[0].descricao").value("Receita arrecadada nº " + id + " (AUD-1)"))
                .andExpect(jsonPath("$.itens[1].tipo").value("INCLUSAO"))
                .andReturn().getResponse().getContentAsString();
        List<Map<String, String>> situacao = JsonPath.read(json, "$.itens[0].alteracoes[?(@.campo == 'Situação')]");
        org.assertj.core.api.Assertions.assertThat(situacao).singleElement()
                .satisfies(a -> {
                    org.assertj.core.api.Assertions.assertThat(a.get("antes")).isEqualTo("REGISTRADA");
                    org.assertj.core.api.Assertions.assertThat(a.get("depois")).isEqualTo("ESTORNADA");
                });
        List<Map<String, String>> valor = JsonPath.read(json, "$.itens[1].alteracoes[?(@.campo == 'Valor')]");
        org.assertj.core.api.Assertions.assertThat(valor).singleElement()
                .satisfies(a -> org.assertj.core.api.Assertions.assertThat(a.get("depois")).isEqualTo("250.40"));

        // exclusão lógica pelo Administrador
        int outra = novaReceita("AUD-2");
        enviar(post("/api/v1/arrecadacoes/" + outra + "/exclusao"), administrador(), "{\"motivo\":\"Teste de exclusão\"}", 204);
        mvc.perform(get("/api/v1/auditoria/eventos").with(administrador())
                        .param("tipo", "EXCLUSAO_LOGICA").param("usuario", "ADMIN.AUDIT").param("modulo", "receita"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itens[0].registroId").value(String.valueOf(outra)))
                .andExpect(jsonPath("$.itens[0].motivo").value("Teste de exclusão"))
                .andExpect(jsonPath("$.itens[0].usuario").value("admin.auditoria"));

        // busca por texto e exportação em planilha
        mvc.perform(get("/api/v1/auditoria/eventos").with(controleInterno()).param("texto", "duplicado NA auditoria"))
                .andExpect(jsonPath("$.itens[*].registroId", hasItem(String.valueOf(id))));
        mvc.perform(get("/api/v1/auditoria/eventos.csv").with(controleInterno()).param("tipo", "ESTORNO"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Data e hora;Usuário;Módulo;Tipo;Registro;Motivo;Campos alterados")))
                .andExpect(content().string(containsString("\"Duplicado na auditoria\"")))
                .andExpect(content().string(containsString("Situação: REGISTRADA → ESTORNADA")));
    }

    @Test
    void mudancasDePerfilEDeAcessoDosUsuariosFicamNaTrilha() throws Exception {
        String perfil = enviar(post("/api/v1/perfis"), administrador(),
                "{\"nome\":\"Auditado\",\"acessos\":{\"receita\":\"CONSULTA\"}}", 201);
        int perfilId = JsonPath.read(perfil, "$.id");
        enviar(put("/api/v1/perfis/" + perfilId), administrador(),
                "{\"nome\":\"Auditado\",\"acessos\":{\"receita\":\"EDICAO\",\"contratos\":\"CONSULTA\"}}", 200);

        String usuario = enviar(post("/api/v1/usuarios"), administrador(),
                "{\"login\":\"maria.auditada\",\"nome\":\"Maria\",\"perfis\":[%d]}".formatted(perfilId), 201);
        int usuarioId = JsonPath.read(usuario, "$.id");
        enviar(put("/api/v1/usuarios/" + usuarioId), administrador(),
                "{\"nome\":\"Maria\",\"ativo\":false,\"perfis\":[%d]}".formatted(perfilId), 200);

        String json = mvc.perform(get("/api/v1/auditoria/eventos").with(administrador()).param("modulo", "perfis")
                        .param("tipo", "ACESSO").param("texto", "auditad"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(4))
                .andExpect(jsonPath("$.itens[0].descricao").value("Usuário maria.auditada (Maria) alterado"))
                .andExpect(jsonPath("$.itens[0].usuario").value("admin.auditoria"))
                .andExpect(jsonPath("$.itens[1].descricao").value("Usuário maria.auditada (Maria) cadastrado"))
                .andExpect(jsonPath("$.itens[2].descricao").value("Perfil Auditado alterado"))
                .andReturn().getResponse().getContentAsString();

        List<Map<String, String>> ativo = JsonPath.read(json, "$.itens[0].alteracoes[?(@.campo == 'Ativo')]");
        org.assertj.core.api.Assertions.assertThat(ativo).singleElement()
                .satisfies(a -> org.assertj.core.api.Assertions.assertThat(a).containsEntry("antes", "Sim").containsEntry("depois", "Não"));
        List<Map<String, String>> perfis = JsonPath.read(json, "$.itens[1].alteracoes[?(@.campo == 'Perfis')]");
        org.assertj.core.api.Assertions.assertThat(perfis).singleElement()
                .satisfies(a -> org.assertj.core.api.Assertions.assertThat(a).containsEntry("depois", "Auditado"));
        List<Map<String, String>> receita = JsonPath.read(json, "$.itens[2].alteracoes[?(@.campo == 'Acesso: Receita')]");
        org.assertj.core.api.Assertions.assertThat(receita).singleElement()
                .satisfies(a -> org.assertj.core.api.Assertions.assertThat(a)
                        .containsEntry("antes", "Apenas consulta").containsEntry("depois", "Consulta, inclusão e alteração"));
    }

    @Test
    void soAdministradorEControleInternoConsultam() throws Exception {
        mvc.perform(get("/api/v1/auditoria/eventos").with(gestor())).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/auditoria/eventos").with(operador())).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/auditoria/eventos").with(controleInterno())).andExpect(status().isOk());
        mvc.perform(get("/api/v1/auditoria/eventos").with(administrador())).andExpect(status().isOk());

        // perfil padrão novo e módulo Auditoria no menu de quem tem o perfil
        mvc.perform(get("/api/v1/usuario-atual").with(controleInterno()))
                .andExpect(jsonPath("$.perfis", hasItem("Controle Interno e Corregedoria")))
                .andExpect(jsonPath("$.modulos[*].chave", hasItem("auditoria")))
                .andExpect(jsonPath("$.acessos.auditoria").value("CONSULTA"))
                .andExpect(jsonPath("$.acessos.receita").value("CONSULTA"));

        mvc.perform(get("/api/v1/auditoria/filtros").with(controleInterno()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.modulos[*].codigo", hasItem("contratos")))
                .andExpect(jsonPath("$.tipos[*].codigo", hasItem("EXCLUSAO_LOGICA")));

        // período invertido
        mvc.perform(get("/api/v1/auditoria/eventos").with(controleInterno()).param("de", "2026-12-10").param("ate", "2026-12-01"))
                .andExpect(status().isUnprocessableContent());
        // período sem eventos
        mvc.perform(get("/api/v1/auditoria/eventos").with(controleInterno()).param("de", "2000-01-01").param("ate", "2000-01-31"))
                .andExpect(jsonPath("$.total").value(0));
    }
}
