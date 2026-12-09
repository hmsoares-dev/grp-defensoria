package br.gov.sp.defensoria.grp;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Sobe um PostgreSQL real (Testcontainers), aplica as migrações Flyway e consulta a API. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ClassificacaoApiIT.Banco.class)
class ClassificacaoApiIT {

    @TestConfiguration(proxyBeanMethods = false)
    static class Banco {
        @Bean
        @ServiceConnection
        PostgreSQLContainer postgres() {
            return new PostgreSQLContainer("postgres:18-alpine");
        }

        /** Nos testes o token é montado pelo jwt() do Spring Security; não há Keycloak. */
        @Bean
        JwtDecoder jwtDecoder() {
            return token -> {
                throw new BadJwtException("Token não aceito em teste");
            };
        }
    }

    @Autowired
    MockMvc mvc;

    @Test
    void listaAsNaturezasDaCargaInicial() throws Exception {
        mvc.perform(get("/api/v1/naturezas-receita")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CONSULTA"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(greaterThanOrEqualTo(34)))
                .andExpect(jsonPath("$[0].codigo").value("1122.01.11"));
    }

    @Test
    void listaAsFontesDeRecurso() throws Exception {
        mvc.perform(get("/api/v1/fontes-recurso")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_CONSULTA"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(greaterThanOrEqualTo(18)));
    }

    @Test
    void recusaSemLogin() throws Exception {
        mvc.perform(get("/api/v1/naturezas-receita")).andExpect(status().isUnauthorized());
    }
}
