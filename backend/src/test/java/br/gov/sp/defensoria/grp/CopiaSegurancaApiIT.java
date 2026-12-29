package br.gov.sp.defensoria.grp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Cópia de segurança de verdade: pg_dump dentro do contêiner, como no computador local, e recuperação noutro banco. */
@SpringBootTest
@AutoConfigureMockMvc
class CopiaSegurancaApiIT {

    static final PostgreSQLContainer BANCO = new PostgreSQLContainer("postgres:18-alpine");
    @TempDir
    static Path pasta;

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry r) {
        BANCO.start();
        r.add("spring.datasource.url", BANCO::getJdbcUrl);
        r.add("spring.datasource.username", BANCO::getUsername);
        r.add("spring.datasource.password", BANCO::getPassword);
        r.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", () -> "http://localhost:1/realms/teste");
        r.add("grp.copia.ativa", () -> "true");
        r.add("grp.copia.pasta", () -> pasta + "/x/../copias");
        r.add("grp.copia.prefixo", () -> "docker,exec,-i," + BANCO.getContainerId());
    }

    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcTemplate jdbc;

    @AfterEach
    void limpar() {
        jdbc.update("DELETE FROM comum.copia_seguranca");
        jdbc.update("DELETE FROM comum.regra_vigencia WHERE criado_por <> 'migracao'");
        jdbc.update("UPDATE comum.regra_vigencia SET fim = NULL WHERE regra LIKE 'COPIA_%'");
    }

    private static RequestPostProcessor papel(String papel) {
        return jwt().jwt(j -> j.subject(papel.toLowerCase())).authorities(new SimpleGrantedAuthority("ROLE_" + papel));
    }

    private ResultActions copiar() throws Exception {
        return mvc.perform(post("/api/v1/copias-seguranca").with(papel("ADMINISTRADOR"))).andExpect(status().isOk());
    }

    private ResultActions situacao() throws Exception {
        return mvc.perform(get("/api/v1/copias-seguranca").with(papel("ADMINISTRADOR"))).andExpect(status().isOk());
    }

    private ResultActions mudar(String regra, String valor) throws Exception {
        return mvc.perform(post("/api/v1/regras-sistema/{r}/vigencias", regra).with(papel("ADMINISTRADOR"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"valor\":\"%s\",\"inicio\":\"%s\",\"motivo\":\"Teste\"}".formatted(valor, LocalDate.now())));
    }

    @Test
    void copiaParaAsDuasPastasEOsDadosVoltamNoutroBanco() throws Exception {
        Path segunda = pasta.resolve("segunda");
        mudar("COPIA_SEGUNDA_PASTA", segunda.toString()).andExpect(status().isCreated());
        copiar().andExpect(jsonPath("$.erro").isEmpty()).andExpect(jsonPath("$.erroSegunda").isEmpty())
                .andExpect(jsonPath("$.disponivel").value(true)).andExpect(jsonPath("$.solicitadaPor").value("administrador"));
        situacao().andExpect(jsonPath("$.avisos", hasSize(0))).andExpect(jsonPath("$.copias", hasSize(1)));

        Path arquivo = Path.of(jdbc.queryForObject("SELECT arquivo FROM comum.copia_seguranca", String.class));
        assertThat(segunda.resolve(arquivo.getFileName())).hasSameBinaryContentAs(arquivo);

        BANCO.copyFileToContainer(org.testcontainers.utility.MountableFile.forHostPath(arquivo), "/tmp/c.dump");
        assertThat(BANCO.execInContainer("createdb", "-U", BANCO.getUsername(), "volta").getExitCode()).isZero();
        var volta = BANCO.execInContainer("pg_restore", "--exit-on-error", "-U", BANCO.getUsername(), "-d", "volta", "/tmp/c.dump");
        assertThat(volta.getExitCode()).as(volta.getStderr()).isZero();
        String sql = "SELECT count(*) FROM receita.natureza_receita";
        assertThat(BANCO.execInContainer("psql", "-U", BANCO.getUsername(), "-d", "volta", "-tAc", sql).getStdout().trim())
                .isEqualTo(jdbc.queryForObject(sql, String.class)).isNotEqualTo("0");
    }

    private ResultActions escolher(String qual, Path onde) throws Exception {
        return mvc.perform(put("/api/v1/copias-seguranca/local").with(papel("ADMINISTRADOR"))
                .contentType(MediaType.APPLICATION_JSON)
                .content(onde == null ? "{\"qual\":\"" + qual + "\"}" : "{\"qual\":\"" + qual + "\",\"pasta\":\"" + onde + "\"}"));
    }

    @Test
    void escolheNaTelaOndeGravarETrocaNoMesmoDia() throws Exception {
        Path nova = pasta.resolve("nova");
        Path outra = pasta.resolve("outra");
        escolher("PRINCIPAL", nova).andExpect(status().isOk()).andExpect(jsonPath("$.pasta").value(nova.toString()));
        escolher("SEGUNDA", nova).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(containsString("mesma pasta")));
        escolher("PRINCIPAL", outra).andExpect(status().isOk()).andExpect(jsonPath("$.pasta").value(outra.toString()));
        copiar().andExpect(jsonPath("$.arquivo").value(containsString(outra.toString())));
        escolher("SEGUNDA", nova).andExpect(jsonPath("$.segundaPasta").value(nova.toString()));
        escolher("SEGUNDA", null).andExpect(jsonPath("$.segundaPasta").isEmpty());

        Path ocupado = Files.writeString(pasta.resolve("nao-e-pasta"), "x");
        escolher("PRINCIPAL", ocupado).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(containsString("não consegue gravar")));
        mvc.perform(get("/api/v1/copias-seguranca/pastas").param("caminho", pasta.toString()).with(papel("ADMINISTRADOR")))
                .andExpect(jsonPath("$.pastas[*].nome", hasItem("nova"))).andExpect(jsonPath("$.pastas[*].nome", not(hasItem("nao-e-pasta"))));
        mvc.perform(get("/api/v1/copias-seguranca/pastas").with(papel("ADMINISTRADOR")))
                .andExpect(jsonPath("$.pastas").isNotEmpty());
        mvc.perform(get("/api/v1/copias-seguranca/pastas").with(papel("MASTER"))).andExpect(status().isForbidden());
    }

    @Test
    void falhaFicaRegistradaEAvisada() throws Exception {
        Path ocupado = Files.writeString(pasta.resolve("isto-e-um-arquivo"), "x");
        mudar("COPIA_PASTA", ocupado.toString()).andExpect(status().isCreated());
        copiar().andExpect(jsonPath("$.erro").isNotEmpty()).andExpect(jsonPath("$.arquivo").isEmpty());
        mvc.perform(get("/api/v1/copias-seguranca/avisos").with(papel("ADMINISTRADOR")))
                .andExpect(jsonPath("$.avisos[0]").value(containsString("falhou")));
    }

    @Test
    void avisaSeASegundaPastaFalhaOuSeOArquivoSome() throws Exception {
        Path ocupado = Files.writeString(pasta.resolve("outro-arquivo"), "x");
        mudar("COPIA_SEGUNDA_PASTA", ocupado.toString()).andExpect(status().isCreated());
        copiar().andExpect(jsonPath("$.erro").isEmpty()).andExpect(jsonPath("$.erroSegunda").isNotEmpty());
        situacao().andExpect(jsonPath("$.avisos", hasSize(1)))
                .andExpect(jsonPath("$.avisos[0]").value(containsString("segunda pasta")));
        Files.delete(Path.of(jdbc.queryForObject("SELECT arquivo FROM comum.copia_seguranca", String.class)));
        situacao().andExpect(jsonPath("$.avisos", hasSize(2))).andExpect(jsonPath("$.copias[0].disponivel").value(false));
    }

    @Test
    void soOAdministradorEAPastaPrecisaSerCompleta() throws Exception {
        for (String p : new String[] {"MASTER", "GESTOR", "CONSULTA"}) {
            mvc.perform(get("/api/v1/copias-seguranca").with(papel(p))).andExpect(status().isForbidden());
            mvc.perform(post("/api/v1/copias-seguranca").with(papel(p))).andExpect(status().isForbidden());
        }
        mudar("COPIA_SEGUNDA_PASTA", "copias").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(containsString("caminho completo")));
        mudar("COPIA_HORARIO", "24").andExpect(status().isUnprocessableContent());
    }
}
