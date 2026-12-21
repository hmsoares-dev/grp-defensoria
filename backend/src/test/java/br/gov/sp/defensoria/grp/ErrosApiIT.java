package br.gov.sp.defensoria.grp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jayway.jsonpath.JsonPath;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Erros com o login ligado e o servidor web de verdade (o MockMvc não passa pela página de erro interna):
 * cada um chega com o seu código HTTP, e não como "acesso negado". Confere também a trava da auditoria.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = "spring.servlet.multipart.max-file-size=1KB")
@Import({ClassificacaoApiIT.Banco.class, ErrosApiIT.Login.class})
class ErrosApiIT {

    @TestConfiguration(proxyBeanMethods = false)
    static class Login {
        /** O texto do token é o papel do usuário. */
        @Bean
        @Primary
        JwtDecoder loginDeMentira() {
            return token -> Jwt.withTokenValue(token).header("alg", "none").subject("teste")
                    .claim("realm_access", Map.of("roles", List.of(token))).build();
        }

        @Bean
        Quebrados quebrados() {
            return new Quebrados();
        }
    }

    @RestController
    static class Quebrados {
        @GetMapping("/api/v1/teste/inesperado")
        String inesperado() {
            throw new IllegalStateException("detalhe interno");
        }

        @GetMapping("/api/v1/teste/conflito")
        String conflito() {
            throw new ObjectOptimisticLockingFailureException("Contrato", 1L);
        }
    }

    @LocalServerPort
    int porta;

    @Autowired
    JdbcTemplate jdbc;

    private final HttpClient http = HttpClient.newHttpClient();

    private HttpResponse<String> chamar(String metodo, String caminho, String tipo, String corpo, String papel) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + porta + caminho))
                .method(metodo, corpo == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(corpo));
        if (papel != null) {
            b.header("Authorization", "Bearer " + papel);
        }
        if (tipo != null) {
            b.header("Content-Type", tipo);
        }
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String detalhe(HttpResponse<String> r, int status) {
        assertThat(r.statusCode()).as(r.body()).isEqualTo(status);
        return JsonPath.read(r.body(), "$.detail");
    }

    @Test
    void cadaErroComOSeuCodigo() throws Exception {
        assertThat(detalhe(chamar("POST", "/api/v1/fornecedores", "application/json", "{quebrado", "ADMINISTRADOR"), 400))
                .contains("formato inválido");
        assertThat(detalhe(chamar("GET", "/api/v1/contratos/abc", null, null, "ADMINISTRADOR"), 400)).contains("formato inválido");
        assertThat(detalhe(chamar("GET", "/api/v1/nao-existe", null, null, "ADMINISTRADOR"), 404)).contains("não encontrado");
        assertThat(detalhe(chamar("GET", "/api/v1/teste/conflito", null, null, "ADMINISTRADOR"), 409)).contains("Outra pessoa");
        HttpResponse<String> r = chamar("GET", "/api/v1/teste/inesperado", null, null, "ADMINISTRADOR");
        assertThat(detalhe(r, 500)).contains((String) JsonPath.read(r.body(), "$.codigo"));
        assertThat(r.body()).doesNotContain("detalhe interno");
    }

    @Test
    void arquivoGrandeDemais() throws Exception {
        String corpo = "--x\r\nContent-Disposition: form-data; name=\"arquivo\"; filename=\"a.xlsx\"\r\n\r\n" + "a".repeat(5000) + "\r\n--x--\r\n";
        assertThat(detalhe(chamar("POST", "/api/v1/pca/demandas/importacao?unidadeGestoraId=1&ano=2026",
                "multipart/form-data; boundary=x", corpo, "ADMINISTRADOR"), 413)).contains("tamanho máximo");
    }

    /** Endereço que o filtro do Spring Security rejeita: a resposta passa pela página de erro interna. */
    @Test
    void enderecoMalformadoNaoViraAcessoNegado() throws Exception {
        try (Socket s = new Socket("localhost", porta)) {
            OutputStream o = s.getOutputStream();
            o.write(("GET /api//v1/contratos HTTP/1.1\r\nHost: localhost\r\nAuthorization: Bearer ADMINISTRADOR\r\n"
                    + "Connection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            InputStream i = s.getInputStream();
            assertThat(new String(i.readAllBytes(), StandardCharsets.UTF_8)).startsWith("HTTP/1.1 400");
        }
    }

    @Test
    void semLoginOuSemPerfilContinuaBarrado() throws Exception {
        assertThat(chamar("GET", "/api/v1/contratos", null, null, null).statusCode()).isEqualTo(401);
        assertThat(chamar("GET", "/api/v1/perfis", null, null, "OPERADOR").statusCode()).isEqualTo(403);
        // Swagger desligado: o endereço nem é liberado
        assertThat(chamar("GET", "/v3/api-docs", null, null, null).statusCode()).isEqualTo(401);
        assertThat(chamar("GET", "/swagger-ui/index.html", null, null, "ADMINISTRADOR").statusCode()).isEqualTo(403);
    }

    @Test
    void trilhaDeAuditoriaNaoMudaNemPeloBanco() {
        jdbc.update("INSERT INTO comum.evento_auditoria (ocorrido_em, usuario, modulo, tipo, objeto, tabela, descricao) "
                + "VALUES (now(), 'teste', 'receita', 'INCLUSAO', 'Teste', 'x', 'Teste')");
        for (String sql : List.of("UPDATE comum.evento_auditoria SET usuario = 'outro'", "DELETE FROM comum.evento_auditoria",
                "TRUNCATE comum.evento_auditoria")) {
            assertThatThrownBy(() -> jdbc.update(sql)).isInstanceOf(DataAccessException.class)
                    .hasStackTraceContaining("nem apagada");
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM comum.evento_auditoria WHERE usuario = 'teste'", Long.class)).isPositive();
    }
}
