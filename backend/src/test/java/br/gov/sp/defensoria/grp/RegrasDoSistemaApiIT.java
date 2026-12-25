package br.gov.sp.defensoria.grp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.receita.dominio.EfeitoAnoAnterior;
import com.jayway.jsonpath.JsonPath;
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

/** Regras ajustáveis em Tabelas: quem muda, vigência, histórico e o efeito na receita. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ClassificacaoApiIT.Banco.class)
class RegrasDoSistemaApiIT {

    private static final String RESTITUICAO = "RECEITA_RESTITUICAO_ANO_ANTERIOR";

    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcTemplate jdbc;

    /** As outras classes usam o mesmo banco e contam com as regras iniciais. */
    @AfterEach
    void voltarAoInicio() {
        jdbc.update("DELETE FROM comum.regra_vigencia WHERE criado_por <> 'migracao'");
        jdbc.update("UPDATE comum.regra_vigencia SET fim = NULL");
    }

    private static RequestPostProcessor papel(String papel) {
        return jwt().jwt(j -> j.subject(papel.toLowerCase())).authorities(new SimpleGrantedAuthority("ROLE_" + papel));
    }

    private ResultActions mudar(String regra, String valor, LocalDate inicio, String papel) throws Exception {
        return mvc.perform(post("/api/v1/regras-sistema/{r}/vigencias", regra).with(papel(papel))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"valor\":\"%s\",\"inicio\":\"%s\",\"motivo\":\"Orientação nova\"}".formatted(valor, inicio)));
    }

    /** Põe a regra em vigor num período antigo, para lançar em anos que nenhuma outra classe usa. */
    private void vigenciaAntiga(String regra, String valor, String inicio) {
        jdbc.update("UPDATE comum.regra_vigencia SET fim = DATE '" + inicio + "' - 1 WHERE regra = ? AND fim IS NULL", regra);
        jdbc.update("INSERT INTO comum.regra_vigencia (regra, valor, inicio, motivo, criado_por) VALUES (?, ?, ?::date, 'x', 'teste')",
                regra, valor, inicio);
    }

    private int lancar(String data, String valor) throws Exception {
        return JsonPath.read(mvc.perform(post("/api/v1/arrecadacoes").with(papel("OPERADOR"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"unidadeGestoraId":3,"naturezaId":1,"dataCredito":"%s","fonteId":2,"valor":%s,"tipoDocumento":"DEPOSITO"}
                                """.formatted(data, valor)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    }

    private ResultActions restituir(int id, String data, String valor) throws Exception {
        return mvc.perform(post("/api/v1/arrecadacoes/{id}/movimentos", id).with(papel("OPERADOR"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"tipo\":\"RESTITUICAO\",\"data\":\"%s\",\"valor\":%s,\"motivo\":\"x\"}".formatted(data, valor)));
    }

    private ResultActions realizado(int ano) throws Exception {
        return mvc.perform(get("/api/v1/previsoes-receita/comparativo").param("exercicio", "" + ano)
                .param("unidadeGestoraId", "3").with(papel("CONSULTA"))).andExpect(status().isOk());
    }

    @Test
    void soAdministradorMudaEAAnteriorFicaNoHistorico() throws Exception {
        LocalDate hoje = LocalDate.now();
        mudar(RESTITUICAO, "NAO_DIMINUI", hoje, "GESTOR").andExpect(status().isForbidden());
        mudar(RESTITUICAO, "NAO_DIMINUI", hoje, "MASTER").andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/regras-sistema").with(papel("OPERADOR"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.podeAlterar").value(false));

        mudar(RESTITUICAO, "NAO_DIMINUI", hoje, "ADMINISTRADOR").andExpect(status().isCreated());
        mvc.perform(get("/api/v1/regras-sistema").with(papel("ADMINISTRADOR")))
                .andExpect(jsonPath("$.podeAlterar").value(true))
                .andExpect(jsonPath("$.regras[0].codigo").value(RESTITUICAO))
                .andExpect(jsonPath("$.regras[0].modulo").value("Receita"))
                .andExpect(jsonPath("$.regras[0].vigencias.length()").value(2))
                .andExpect(jsonPath("$.regras[0].vigencias[0].valor").value("NAO_DIMINUI"))
                .andExpect(jsonPath("$.regras[0].vigencias[0].inicio").value(hoje.toString()))
                .andExpect(jsonPath("$.regras[0].vigencias[0].fim").isEmpty())
                .andExpect(jsonPath("$.regras[0].vigencias[0].registradoPor").value("administrador"))
                .andExpect(jsonPath("$.regras[0].vigencias[1].fim").value(hoje.minusDays(1).toString()));
        mvc.perform(get("/api/v1/auditoria/eventos").param("tabela", "comum.regra_vigencia").with(papel("ADMINISTRADOR")))
                .andExpect(jsonPath("$.itens[0].objeto").value("Regra do sistema"))
                .andExpect(jsonPath("$.itens[0].modulo").value("tabelas"));
    }

    @Test
    void recusaDataPassadaOpcaoErradaERepetidaECancelaAMarcada() throws Exception {
        LocalDate hoje = LocalDate.now();
        mudar(RESTITUICAO, "NAO_DIMINUI", hoje.minusDays(1), "ADMINISTRADOR").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(containsString("a partir de hoje")));
        mudar(RESTITUICAO, "ANO_DO_LANCAMENTO", hoje, "ADMINISTRADOR").andExpect(status().isUnprocessableContent());
        mudar("RECEITA_ESTORNO_ANO_ANTERIOR", "NAO_DIMINUI", hoje, "ADMINISTRADOR").andExpect(status().isUnprocessableContent());
        mvc.perform(delete("/api/v1/regras-sistema/{r}/vigencias/marcada", RESTITUICAO).with(papel("ADMINISTRADOR")))
                .andExpect(status().isUnprocessableContent());

        mudar(RESTITUICAO, "ANO_DA_RECEITA", hoje.plusDays(10), "ADMINISTRADOR").andExpect(status().isCreated());
        mudar(RESTITUICAO, "NAO_DIMINUI", hoje.plusDays(20), "ADMINISTRADOR").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(containsString("Cancele")));
        mvc.perform(delete("/api/v1/regras-sistema/{r}/vigencias/marcada", RESTITUICAO).with(papel("GESTOR")))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/regras-sistema/{r}/vigencias/marcada", RESTITUICAO).with(papel("ADMINISTRADOR")))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/regras-sistema").with(papel("ADMINISTRADOR")))
                .andExpect(jsonPath("$.regras[0].vigencias.length()").value(1))
                .andExpect(jsonPath("$.regras[0].vigencias[0].fim").isEmpty());
    }

    @Test
    void valeARegraDaDataDaRestituicaoEOJaLancadoNaoMuda() throws Exception {
        vigenciaAntiga(RESTITUICAO, "ANO_DA_RECEITA", "2022-01-01");
        vigenciaAntiga(RESTITUICAO, "NAO_DIMINUI", "2023-01-01");
        int id = lancar("2020-05-10", "100");

        // 2021: regra inicial, conta no ano da restituição
        restituir(id, "2021-02-01", "10").andExpect(status().isCreated());
        // 2022: conta em dezembro do ano da receita, que precisa estar aberto
        fechar(2020, 12, true);
        restituir(id, "2022-02-01", "20").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(containsString("dezembro de 2020")));
        fechar(2020, 12, false);
        restituir(id, "2022-02-01", "20").andExpect(status().isCreated());
        // 2023: só registra, mas o que resta da receita diminui
        restituir(id, "2023-02-01", "30").andExpect(status().isCreated())
                .andExpect(jsonPath("$.valorLiquido").value(40.00));

        realizado(2020).andExpect(jsonPath("$.totalRealizado").value(80.00));
        realizado(2021).andExpect(jsonPath("$.totalRealizado").value(-10.00));
        realizado(2022).andExpect(jsonPath("$.totalRealizado").value(0));
        realizado(2023).andExpect(jsonPath("$.totalRealizado").value(0));
        mvc.perform(get("/api/v1/arrecadacoes").param("unidadeGestoraId", "3").param("inicio", "2023-01-01")
                        .param("fim", "2023-12-31").with(papel("CONSULTA")))
                .andExpect(jsonPath("$.totalDevolvido").value(0));
        mvc.perform(get("/api/v1/arrecadacoes/{id}/movimentos", id).with(papel("CONSULTA")))
                .andExpect(jsonPath("$[1].exercicio").value(2020))
                .andExpect(jsonPath("$[1].competencia").value(12))
                .andExpect(jsonPath("$[1].data").value("2022-02-01"))
                .andExpect(jsonPath("$[2].diminuiReceita").value(false));

        // restituição do mesmo ano da receita não depende da regra
        restituir(lancar("2023-03-01", "50"), "2023-04-01", "5").andExpect(status().isCreated());
        realizado(2023).andExpect(jsonPath("$.totalRealizado").value(45.00));
    }

    private void fechar(int ano, int mes, boolean fechado) throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .put("/api/v1/meses-receita/{a}/{m}", ano, mes).with(papel("ADMINISTRADOR"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"fechado\":" + fechado + ",\"motivo\":\"x\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void asOpcoesDasRegrasDaReceitaSaoAsQueOModuloEntende() {
        for (RegraSistema r : RegraSistema.values()) {
            if (r.name().endsWith("_ANO_ANTERIOR")) {
                r.opcoes().forEach(o -> assertThat(EfeitoAnoAnterior.valueOf(o.valor())).isNotNull());
            }
        }
    }
}
