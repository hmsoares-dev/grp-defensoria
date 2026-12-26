package br.gov.sp.defensoria.grp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.receita.aplicacao.ArrecadacaoService;
import br.gov.sp.defensoria.grp.receita.aplicacao.ArrecadacaoService.NovaArrecadacao;
import br.gov.sp.defensoria.grp.receita.aplicacao.PrevisaoReceitaService;
import br.gov.sp.defensoria.grp.receita.dominio.TipoDocumento;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Totais iguais em todas as telas, mês fechado que não muda e aviso de receita repetida. Cada teste usa um ano só seu. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ClassificacaoApiIT.Banco.class)
class ReceitaFechamentoApiIT {

    @Autowired
    MockMvc mvc;
    @Autowired
    ArrecadacaoService arrecadacao;
    @Autowired
    PrevisaoReceitaService previsao;
    @Autowired
    PlatformTransactionManager transacoes;
    @Autowired
    JdbcTemplate jdbc;

    static RequestPostProcessor papel(String papel) {
        return jwt().jwt(j -> j.subject(papel.toLowerCase())).authorities(new SimpleGrantedAuthority("ROLE_" + papel));
    }

    private ResultActions enviar(MockHttpServletRequestBuilder pedido, String corpo) throws Exception {
        return mvc.perform(pedido.with(papel("ADMINISTRADOR")).contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    private ResultActions lancar(String data, String valor, String documento, String extra) throws Exception {
        return enviar(post("/api/v1/arrecadacoes"), """
                {"unidadeGestoraId":1,"dataCredito":"%s","naturezaId":1,"fonteId":13,"valor":%s,"tipoDocumento":"DEPOSITO"%s%s}
                """.formatted(data, valor, documento == null ? "" : ",\"numeroDocumento\":\"" + documento + "\"", extra));
    }

    private int lancada(String data, String valor, String documento) throws Exception {
        return JsonPath.read(lancar(data, valor, documento, "").andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id");
    }

    private ResultActions mes(int ano, int mes, String corpo) throws Exception {
        return enviar(put("/api/v1/meses-receita/{a}/{m}", ano, mes), corpo);
    }

    private void conferirTotais(int ano, double total) throws Exception {
        mvc.perform(get("/api/v1/arrecadacoes").param("inicio", ano + "-01-01").param("fim", ano + "-12-31")
                .with(papel("CONSULTA"))).andExpect(jsonPath("$.totalValor").value(total));
        mvc.perform(get("/api/v1/previsoes-receita/comparativo").param("exercicio", "" + ano)
                .with(papel("CONSULTA"))).andExpect(jsonPath("$.totalRealizado").value(total));
        mvc.perform(get("/api/v1/previsoes-receita/comparativo-mensal").param("exercicio", "" + ano)
                .with(papel("CONSULTA"))).andExpect(jsonPath("$.meses[0].realizado").value(total));
    }

    @Test
    void estornadasEExcluidasFicamForaDeTodosOsTotais() throws Exception {
        lancada("2019-01-10", "40", "TOT-1");
        int excluida = lancada("2019-01-11", "100", "TOT-2");
        int estornada = lancada("2019-01-12", "20", "TOT-3");
        enviar(post("/api/v1/arrecadacoes/{id}/exclusao", excluida), "{\"motivo\":\"x\"}").andExpect(status().isNoContent());
        enviar(post("/api/v1/arrecadacoes/{id}/movimentos", estornada), ArrecadacaoApiIT.estorno("2019-01-13", "20", "x"))
                .andExpect(status().isCreated());
        conferirTotais(2019, 40);

        // estornada não pode mais ser excluída; as que foram, antes desta regra, também ficam fora dos totais
        enviar(post("/api/v1/arrecadacoes/{id}/exclusao", estornada), "{\"motivo\":\"x\"}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("não pode ser excluída")));
        jdbc.update("""
                UPDATE receita.arrecadacao SET situacao_anterior_exclusao = situacao, situacao = 'EXCLUIDA',
                       excluido_por = 'x', excluido_em = now(), motivo_exclusao = 'x' WHERE id = ?""", estornada);
        conferirTotais(2019, 40);
    }

    @Test
    void mesFechadoNaoAceitaExclusaoEReabrirExigeMotivo() throws Exception {
        int id = lancada("2018-01-10", "40", "FEC-1");
        mes(2018, 1, "{\"fechado\":true}").andExpect(status().isOk());
        enviar(post("/api/v1/arrecadacoes/{id}/exclusao", id), "{\"motivo\":\"x\"}").andExpect(status().isUnprocessableContent());
        conferirTotais(2018, 40);

        mes(2018, 1, "{\"fechado\":false}").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Informe o motivo da reabertura."));
        mes(2018, 1, "{\"fechado\":false,\"motivo\":\" Crédito errado \"}").andExpect(status().isOk())
                .andExpect(jsonPath("$[0].fechado").value(false))
                .andExpect(jsonPath("$[0].motivoReabertura").value("Crédito errado"));
        enviar(post("/api/v1/arrecadacoes/{id}/exclusao", id), "{\"motivo\":\"x\"}").andExpect(status().isNoContent());

        // reabrir de novo com o mesmo motivo também deixa o motivo na trilha
        mes(2018, 1, "{\"fechado\":true}").andExpect(jsonPath("$[0].motivoReabertura").isEmpty());
        mes(2018, 1, "{\"fechado\":false,\"motivo\":\"Crédito errado\"}").andExpect(status().isOk());
        assertThat(jdbc.queryForObject("""
                SELECT count(*) FROM comum.evento_auditoria e JOIN receita.mes_receita m ON e.registro_id = m.id::text
                WHERE e.tabela LIKE '%mes_receita' AND m.exercicio = 2018 AND e.motivo = 'Crédito errado'""", Integer.class))
                .isEqualTo(2);
    }

    @Test
    void naoFechaMesFuturo() throws Exception {
        YearMonth proximo = YearMonth.now().plusMonths(1);
        mes(proximo.getYear(), proximo.getMonthValue(), "{\"fechado\":true}").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("ainda não começou")));
    }

    @Test
    void fechamentoEsperaAGravacaoEmAndamento() throws Exception {
        CountDownLatch gravou = new CountDownLatch(1);
        CountDownLatch liberar = new CountDownLatch(1);
        try (ExecutorService fila = Executors.newFixedThreadPool(2)) {
            Future<?> gravacao = fila.submit(() -> new TransactionTemplate(transacoes).executeWithoutResult(t -> {
                arrecadacao.registrar(nova("2017-03-05", "FILA-1"));
                gravou.countDown();
                aguardar(liberar);
            }));
            assertThat(gravou.await(20, TimeUnit.SECONDS)).isTrue();
            Future<?> fechamento = fila.submit(() -> previsao.definirMes(2017, 3, true, null));
            try {
                assertThatThrownBy(() -> fechamento.get(1, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);
            } finally {
                liberar.countDown();
            }
            gravacao.get(20, TimeUnit.SECONDS);
            fechamento.get(20, TimeUnit.SECONDS);
        }
        assertThat(previsao.meses(2017).get(2).fechado()).isTrue();
    }

    @Test
    void gravacaoEsperaOFechamentoEmAndamentoEERecusada() throws Exception {
        CountDownLatch fechou = new CountDownLatch(1);
        CountDownLatch liberar = new CountDownLatch(1);
        try (ExecutorService fila = Executors.newFixedThreadPool(2)) {
            Future<?> fechamento = fila.submit(() -> new TransactionTemplate(transacoes).executeWithoutResult(t -> {
                previsao.definirMes(2016, 3, true, null);
                fechou.countDown();
                aguardar(liberar);
            }));
            assertThat(fechou.await(20, TimeUnit.SECONDS)).isTrue();
            Future<?> gravacao = fila.submit(() -> arrecadacao.registrar(nova("2016-03-05", "FILA-2")));
            try {
                assertThatThrownBy(() -> gravacao.get(1, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);
            } finally {
                liberar.countDown();
            }
            fechamento.get(20, TimeUnit.SECONDS);
            assertThatThrownBy(() -> gravacao.get(20, TimeUnit.SECONDS)).hasCauseInstanceOf(RegraNegocioException.class);
        }
    }

    private static NovaArrecadacao nova(String data, String documento) {
        return new NovaArrecadacao(null, 1L, LocalDate.parse(data), null, 1L, 13L, new BigDecimal("55"), TipoDocumento.DEPOSITO,
                documento, null, false);
    }

    private static void aguardar(CountDownLatch sinal) {
        try {
            sinal.await(20, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Test
    void avisaReceitaRepetidaEAceitaODocumentoEmOutroAno() throws Exception {
        lancar("2015-02-01", "10", null, "").andExpect(status().isCreated());
        lancar("2015-02-01", "10", null, "").andExpect(status().isConflict()).andExpect(jsonPath("$.confirmar").value(true));
        // com número, ainda parece a que foi lançada sem número
        lancar("2015-02-01", "10", "REP-1", "").andExpect(status().isConflict());
        lancar("2015-02-01", "10", "REP-1", ",\"confirmarRepetida\":true").andExpect(status().isCreated());
        lancar("2015-02-01", "10.01", null, "").andExpect(status().isCreated());

        // mesmo documento: outro ano pode, mesmo ano não, nem com confirmação
        lancar("2014-02-01", "10", "REP-1", "").andExpect(status().isCreated());
        lancar("2014-05-01", "33", "REP-1", ",\"confirmarRepetida\":true").andExpect(status().isUnprocessableContent());
        // documentos com números diferentes são créditos diferentes
        lancar("2014-02-01", "10", "REP-2", "").andExpect(status().isCreated());
    }

    @Test
    void quemSoTemATarefaDeFechamentoAbreATela() throws Exception {
        enviar(post("/api/v1/perfis"), """
                {"nome":"Só fechamento","codigo":"SO_FECHAMENTO","acessos":{"receita.fechamento-meses":"EDICAO"}}
                """).andExpect(status().isCreated());
        mvc.perform(get("/api/v1/meses-receita").param("exercicio", "2013").with(papel("SO_FECHAMENTO"))).andExpect(status().isOk());
        mvc.perform(get("/api/v1/arrecadacoes").with(papel("SO_FECHAMENTO"))).andExpect(status().isForbidden());
    }
}
