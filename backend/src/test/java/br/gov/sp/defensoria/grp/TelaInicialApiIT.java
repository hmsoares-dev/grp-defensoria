package br.gov.sp.defensoria.grp;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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

/** Tela inicial: módulos conforme o perfil e informações/atalhos fixados por usuário. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ClassificacaoApiIT.Banco.class)
class TelaInicialApiIT {

    @Autowired
    MockMvc mvc;

    static RequestPostProcessor usuario(String login, String perfil) {
        return jwt().jwt(j -> j.subject(login)).authorities(new SimpleGrantedAuthority("ROLE_" + perfil));
    }

    @Test
    void semPersonalizacaoDevolveModulosDoPerfilETelaPadrao() throws Exception {
        mvc.perform(get("/api/v1/usuario-atual").with(usuario("gestor.inicio", "GESTOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.login").value("gestor.inicio"))
                .andExpect(jsonPath("$.perfis", contains("Gestor")))
                .andExpect(jsonPath("$.acessos.contratos").value("COMPLETO"))
                .andExpect(jsonPath("$.modulos[*].chave", contains("receita", "orcamento", "pca", "licitacoes", "contratos", "atas", "despesas", "obras", "frota", "imoveis", "unidades", "portal", "equipamentos", "controle-interno")))
                .andExpect(jsonPath("$.telaInicial.personalizada").value(false))
                .andExpect(jsonPath("$.telaInicial.cartoes", hasSize(0)));

        // Operador não enxerga o módulo de Orçamento
        mvc.perform(get("/api/v1/usuario-atual").with(usuario("operador.inicio", "OPERADOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.modulos[*].chave", contains("receita", "pca", "licitacoes", "contratos", "atas", "despesas", "obras", "frota", "imoveis", "unidades", "portal")));
    }

    @Test
    void cadaUsuarioSalvaASuaTelaNaOrdemEscolhida() throws Exception {
        mvc.perform(put("/api/v1/usuario-atual/tela-inicial").with(usuario("consulta.inicio", "CONSULTA"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cartoes":["orcamento.loa-exercicio","receita.previsto-realizado","receita.previsto-realizado"],
                                 "atalhos":["receita.nova-receita"]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.telaInicial.personalizada").value(true))
                .andExpect(jsonPath("$.telaInicial.cartoes", contains("orcamento.loa-exercicio", "receita.previsto-realizado")))
                .andExpect(jsonPath("$.telaInicial.atalhos", contains("receita.nova-receita")));

        mvc.perform(get("/api/v1/usuario-atual").with(usuario("consulta.inicio", "CONSULTA")))
                .andExpect(jsonPath("$.telaInicial.cartoes", contains("orcamento.loa-exercicio", "receita.previsto-realizado")));

        // Outro usuário não vê a tela do colega
        mvc.perform(get("/api/v1/usuario-atual").with(usuario("outro.inicio", "CONSULTA")))
                .andExpect(jsonPath("$.telaInicial.personalizada").value(false));
    }

    @Test
    void itensDeModuloSemAcessoSaoIgnoradosEFormatoEValidado() throws Exception {
        mvc.perform(put("/api/v1/usuario-atual/tela-inicial").with(usuario("operador.fixa", "OPERADOR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cartoes":["orcamento.loa-exercicio","receita.ultimas-receitas"],"atalhos":[]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.telaInicial.cartoes", contains("receita.ultimas-receitas")));

        mvc.perform(put("/api/v1/usuario-atual/tela-inicial").with(usuario("operador.fixa", "OPERADOR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cartoes":["receita;drop table"],"atalhos":[]}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void exigeLogin() throws Exception {
        mvc.perform(get("/api/v1/usuario-atual")).andExpect(status().isUnauthorized());
    }
}
