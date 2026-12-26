package br.gov.sp.defensoria.grp;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Tema das telas: a escolha de cada usuário, e as cores e o tipo de fonte ajustáveis em Tabelas. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ClassificacaoApiIT.Banco.class)
class TemaApiIT {

    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcTemplate jdbc;

    @AfterEach
    void voltarAoInicio() {
        jdbc.update("DELETE FROM comum.regra_vigencia WHERE criado_por <> 'migracao'");
        jdbc.update("UPDATE comum.regra_vigencia SET fim = NULL WHERE regra LIKE 'TEMA_%' OR regra = 'LETRA_DAS_TELAS'");
    }

    private static RequestPostProcessor usuario(String login, String perfil) {
        return jwt().jwt(j -> j.subject(login)).authorities(new SimpleGrantedAuthority("ROLE_" + perfil));
    }

    private ResultActions escolher(String login, String tema) throws Exception {
        return mvc.perform(put("/api/v1/usuario-atual/tema").with(usuario(login, "CONSULTA"))
                .contentType(MediaType.APPLICATION_JSON).content("{\"tema\":\"" + tema + "\"}"));
    }

    private ResultActions consultar(String login) throws Exception {
        return mvc.perform(get("/api/v1/usuario-atual").with(usuario(login, "CONSULTA"))).andExpect(status().isOk());
    }

    private ResultActions mudar(String regra, String valor, LocalDate inicio) throws Exception {
        return mvc.perform(post("/api/v1/regras-sistema/{r}/vigencias", regra).with(usuario("adm.tema", "ADMINISTRADOR"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"valor\":\"%s\",\"inicio\":\"%s\",\"motivo\":\"Validação da Comunicação\"}".formatted(valor, inicio)));
    }

    @Test
    void cadaUsuarioEscolheOSeuTemaSemMexerNaTelaInicial() throws Exception {
        consultar("tema.um")
                .andExpect(jsonPath("$.aparencia.tema").value("CLARO"))
                .andExpect(jsonPath("$.aparencia.temas[*].codigo", contains("CLARO", "ESCURO", "ALTO_CONTRASTE")))
                .andExpect(jsonPath("$.aparencia.temas[0].cores.primario").value("#12493C"))
                .andExpect(jsonPath("$.aparencia.temas[1].cores.fundo").value("#121A17"))
                .andExpect(jsonPath("$.aparencia.temas[1].cores.length()").value(10));
        escolher("tema.um", "ESCURO").andExpect(status().isOk())
                .andExpect(jsonPath("$.aparencia.tema").value("ESCURO"));
        escolher("tema.um", "ALTO_CONTRASTE").andExpect(status().isOk());
        consultar("tema.um")
                .andExpect(jsonPath("$.aparencia.tema").value("ALTO_CONTRASTE"))
                .andExpect(jsonPath("$.telaInicial.personalizada").value(false));
        consultar("tema.dois").andExpect(jsonPath("$.aparencia.tema").value("CLARO"));
        escolher("tema.um", "ROXO").andExpect(status().isBadRequest());
    }

    @Test
    void temaDesligadoEmTabelasVoltaAoClaroEAEscolhaFicaGuardada() throws Exception {
        escolher("tema.tres", "ESCURO").andExpect(status().isOk());
        mudar("TEMA_ESCURO_DISPONIVEL", "NAO_PERMITE", LocalDate.now()).andExpect(status().isCreated());
        consultar("tema.tres")
                .andExpect(jsonPath("$.aparencia.tema").value("CLARO"))
                .andExpect(jsonPath("$.aparencia.temas[*].codigo", contains("CLARO", "ALTO_CONTRASTE")));
        escolher("tema.tres", "ESCURO").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(containsString("não está disponível")));
        voltarAoInicio();
        consultar("tema.tres").andExpect(jsonPath("$.aparencia.tema").value("ESCURO"));
    }

    @Test
    void soOAdministradorMudaOTipoDeFonteEValeParaTodos() throws Exception {
        LocalDate hoje = LocalDate.now();
        consultar("letra.um").andExpect(jsonPath("$.aparencia.letra").value("FIGTREE"));
        mvc.perform(post("/api/v1/regras-sistema/LETRA_DAS_TELAS/vigencias").with(usuario("letra.um", "CONSULTA"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"valor\":\"ARIAL\",\"inicio\":\"%s\",\"motivo\":\"Teste\"}".formatted(hoje)))
                .andExpect(status().isForbidden());
        mudar("LETRA_DAS_TELAS", "GOTICA", hoje).andExpect(status().isUnprocessableContent());
        mudar("LETRA_DAS_TELAS", "ATKINSON", hoje).andExpect(status().isCreated());
        consultar("letra.um").andExpect(jsonPath("$.aparencia.letra").value("ATKINSON"));
        consultar("letra.dois").andExpect(jsonPath("$.aparencia.letra").value("ATKINSON"));
    }

    @Test
    void corNovaValeNaDataERecusaContrasteBaixo() throws Exception {
        LocalDate hoje = LocalDate.now();
        mudar("TEMA_ESCURO_COR_TEXTO", "verde", hoje).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(containsString("#RRGGBB")));
        mudar("TEMA_ESCURO_COR_TEXTO", "#445048", hoje).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(containsString("o mínimo é 4,5")));
        // o fundo também é conferido contra os textos que ficam sobre ele
        mudar("TEMA_ESCURO_COR_FUNDO", "#FFFFFF", hoje).andExpect(status().isUnprocessableContent());

        mudar("TEMA_CLARO_COR_PRIMARIO", "#C9D6C0", hoje).andExpect(status().isUnprocessableContent());
        mudar("TEMA_CLARO_COR_PRIMARIO", "#123C6B", hoje).andExpect(status().isCreated());
        mudar("TEMA_ESCURO_COR_TEXTO", "#ffffff", hoje).andExpect(status().isCreated());
        mudar("TEMA_ESCURO_COR_ALERTA", "#FFB3A0", hoje.plusDays(5)).andExpect(status().isCreated());
        consultar("tema.quatro")
                .andExpect(jsonPath("$.aparencia.temas[0].cores.primario").value("#123C6B"))
                .andExpect(jsonPath("$.aparencia.temas[1].cores.texto").value("#FFFFFF"))
                .andExpect(jsonPath("$.aparencia.temas[1].cores.alerta").value("#FF9C85"));
    }
}
