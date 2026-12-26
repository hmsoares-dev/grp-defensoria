package br.gov.sp.defensoria.grp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Estorno, restituição e dedução em lançamento próprio, e transferência do Tesouro fora da receita. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ClassificacaoApiIT.Banco.class)
class ReceitaMovimentosApiIT {

    @Autowired
    MockMvc mvc;

    private static RequestPostProcessor papel(String papel) {
        return jwt().jwt(j -> j.subject(papel.toLowerCase())).authorities(new SimpleGrantedAuthority("ROLE_" + papel));
    }

    private ResultActions enviar(MockHttpServletRequestBuilder pedido, String papel, String corpo) throws Exception {
        return mvc.perform(pedido.with(papel(papel)).contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    private int lancar(String data, String valor, boolean transferencia) throws Exception {
        return JsonPath.read(enviar(post("/api/v1/arrecadacoes"), "OPERADOR", """
                {%s"unidadeGestoraId":2,"dataCredito":"%s","fonteId":13,"valor":%s,"tipoDocumento":"DEPOSITO"}
                """.formatted(transferencia ? "\"tipo\":\"TRANSFERENCIA_TESOURO\"," : "\"naturezaId\":1,", data, valor))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    }

    private ResultActions mover(int id, String tipo, String data, String valor) throws Exception {
        return enviar(post("/api/v1/arrecadacoes/{id}/movimentos", id), "OPERADOR",
                "{\"tipo\":\"%s\",\"data\":\"%s\",\"valor\":%s,\"motivo\":\"Teste\"}".formatted(tipo, data, valor));
    }

    private void mes(int ano, int mes, boolean fechado) throws Exception {
        enviar(put("/api/v1/meses-receita/{a}/{m}", ano, mes), "ADMINISTRADOR",
                "{\"fechado\":" + fechado + ",\"motivo\":\"x\"}").andExpect(status().isOk());
    }

    private ResultActions comparativo(int ano, String ate) throws Exception {
        return mvc.perform(get("/api/v1/previsoes-receita/comparativo").param("exercicio", "" + ano).param("unidadeGestoraId", "2").param("ate", ate)
                .with(papel("CONSULTA"))).andExpect(status().isOk());
    }

    @Test
    void estornoDeMesFechadoContaNoMesDoEstornoESemMudarOPassado() throws Exception {
        int id = lancar("2008-01-10", "100", false);
        mes(2008, 1, true);

        mover(id, "ESTORNO", "2008-01-20", "30").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(containsString("está fechado")));
        mover(id, "ESTORNO", "2008-03-05", "30").andExpect(status().isCreated())
                .andExpect(jsonPath("$.situacao").value("REGISTRADA"))
                .andExpect(jsonPath("$.valor").value(100.00))
                .andExpect(jsonPath("$.valorLiquido").value(70.00));
        mover(id, "ESTORNO", "2008-03-06", "70").andExpect(status().isCreated())
                .andExpect(jsonPath("$.situacao").value("ESTORNADA"));

        comparativo(2008, "2008-01-31").andExpect(jsonPath("$.totalRealizado").value(100.00));
        comparativo(2008, "2008-12-31").andExpect(jsonPath("$.totalRealizado").value(0))
                .andExpect(jsonPath("$.linhas.length()").value(0));
        mvc.perform(get("/api/v1/previsoes-receita/comparativo-mensal").param("exercicio", "2008").param("unidadeGestoraId", "2").with(papel("CONSULTA")))
                .andExpect(jsonPath("$.meses[0].realizado").value(100.00))
                .andExpect(jsonPath("$.meses[2].realizado").value(-100.00))
                .andExpect(jsonPath("$.meses[11].realizadoAcumulado").value(0));

        // na pesquisa, o estorno pertence ao período dele
        mvc.perform(get("/api/v1/arrecadacoes").param("inicio", "2008-01-01").param("fim", "2008-01-31").with(papel("CONSULTA")))
                .andExpect(jsonPath("$.totalValor").value(100.00));
        mvc.perform(get("/api/v1/arrecadacoes").param("inicio", "2008-03-01").param("fim", "2008-03-31").with(papel("CONSULTA")))
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.totalDevolvido").value(100.00))
                .andExpect(jsonPath("$.totalValor").value(-100.00));
        mvc.perform(get("/api/v1/arrecadacoes/movimentos").param("inicio", "2008-03-01").param("fim", "2008-03-31")
                        .param("naturezaId", "1").with(papel("CONSULTA")))
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.itens[0].movimento.valor").value(70.00))
                .andExpect(jsonPath("$.itens[0].lancamento.id").value(id));
    }

    @Test
    void restituicaoEDeducaoDiminuemAReceitaLiquidaENaoEscondemORecebido() throws Exception {
        int id = lancar("2007-02-10", "200", false);
        mover(id, "RESTITUICAO", "2007-02-15", "50").andExpect(status().isCreated());
        mover(id, "DEDUCAO", "2007-04-01", "20").andExpect(status().isCreated());
        mover(id, "ESTORNO", "2007-05-01", "10").andExpect(status().isCreated());

        comparativo(2007, "2007-12-31")
                .andExpect(jsonPath("$.totalBruto").value(190.00))
                .andExpect(jsonPath("$.totalRestituicoes").value(50.00))
                .andExpect(jsonPath("$.totalDeducoes").value(20.00))
                .andExpect(jsonPath("$.totalRealizado").value(120.00));
        comparativo(2007, "2007-03-01").andExpect(jsonPath("$.totalRealizado").value(150.00));

        // recusas: acima do que resta, antes do crédito, competência anterior e data futura
        mover(id, "RESTITUICAO", "2007-06-01", "120.01").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(containsString("120,00")));
        mover(id, "RESTITUICAO", "2007-02-09", "1").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(containsString("10/02/2007")));
        enviar(post("/api/v1/arrecadacoes/{id}/movimentos", id), "OPERADOR", """
                {"tipo":"ESTORNO","data":"2007-06-01","competencia":1,"valor":1,"motivo":"x"}""")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(containsString("competência")));
        mover(id, "ESTORNO", "2099-01-01", "1").andExpect(status().isUnprocessableContent());
        enviar(post("/api/v1/arrecadacoes/{id}/movimentos", id), "OPERADOR", "{}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.motivo").value("Informe o motivo"));
        enviar(post("/api/v1/arrecadacoes/{id}/movimentos", id), "CONSULTA",
                ArrecadacaoApiIT.estorno("2007-06-01", "1", "x")).andExpect(status().isForbidden());

        // com movimentos, a receita não some; com o resto estornado, ela não vira "estornada"
        enviar(post("/api/v1/arrecadacoes/{id}/exclusao", id), "ADMINISTRADOR", "{\"motivo\":\"x\"}")
                .andExpect(status().isUnprocessableContent());
        mover(id, "ESTORNO", "2007-06-01", "120").andExpect(jsonPath("$.situacao").value("REGISTRADA"))
                .andExpect(jsonPath("$.valorLiquido").value(0));
        mvc.perform(get("/api/v1/arrecadacoes/{id}/movimentos", id).with(papel("CONSULTA")))
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].tipo").value("RESTITUICAO"))
                .andExpect(jsonPath("$[0].registradoPor").value("operador"));
    }

    @Test
    void restituicaoNoAnoSeguinteDiminuiOAnoEmQueFoiFeita() throws Exception {
        int id = lancar("2012-12-20", "80", false);
        mover(id, "RESTITUICAO", "2013-01-15", "30").andExpect(status().isCreated());
        comparativo(2012, "2012-12-31").andExpect(jsonPath("$.totalRealizado").value(80.00));
        comparativo(2013, "2013-12-31").andExpect(jsonPath("$.totalRealizado").value(-30.00));
    }

    @Test
    void transferenciaDoTesouroFicaForaDoPrevistoXRealizado() throws Exception {
        lancar("2011-03-01", "10", false);
        int id = lancar("2011-03-01", "1000", true);
        enviar(post("/api/v1/arrecadacoes"), "OPERADOR", """
                {"tipo":"TRANSFERENCIA_TESOURO","unidadeGestoraId":2,"dataCredito":"2011-03-01","fonteId":13,"valor":1000,
                 "tipoDocumento":"DEPOSITO"}""").andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("transferência")));
        mover(id, "DEDUCAO", "2011-03-02", "1").andExpect(status().isUnprocessableContent());
        mover(id, "RESTITUICAO", "2011-04-02", "100").andExpect(status().isCreated());

        comparativo(2011, "2011-12-31")
                .andExpect(jsonPath("$.totalRealizado").value(10.00))
                .andExpect(jsonPath("$.totalRestituicoes").value(0))
                .andExpect(jsonPath("$.totalTransferencias").value(900.00))
                .andExpect(jsonPath("$.linhas.length()").value(1));
        mvc.perform(get("/api/v1/arrecadacoes").param("inicio", "2011-01-01").param("fim", "2011-12-31").with(papel("CONSULTA")))
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.totalValor").value(10.00))
                .andExpect(jsonPath("$.totalTransferencias").value(900.00));
        mvc.perform(get("/api/v1/arrecadacoes").param("tipo", "TRANSFERENCIA_TESOURO").param("fim", "2011-12-31")
                        .param("inicio", "2011-01-01").with(papel("CONSULTA")))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.itens[0].natureza").isEmpty());

        // receita continua exigindo natureza
        enviar(post("/api/v1/arrecadacoes"), "OPERADOR", """
                {"unidadeGestoraId":2,"dataCredito":"2011-03-01","fonteId":13,"valor":5,"tipoDocumento":"DEPOSITO"}""")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Informe a natureza de receita."));
    }

    @Test
    void estornosAoMesmoTempoNaoPassamDoValorDaReceita() throws Exception {
        int id = lancar("2010-02-10", "100", false);
        List<Future<Integer>> envios = new ArrayList<>();
        try (var fila = Executors.newFixedThreadPool(6)) {
            for (int i = 0; i < 6; i++) {
                envios.add(fila.submit(() -> mover(id, "ESTORNO", "2010-02-11", "60").andReturn().getResponse().getStatus()));
            }
        }
        int aceitos = 0;
        for (Future<Integer> e : envios) {
            if (e.get() == 201) aceitos++;
            else assertThat(e.get()).isEqualTo(422);
        }
        assertThat(aceitos).isEqualTo(1);
    }

    @Test
    void movimentoFicaNaTrilhaComONomeEOMotivo() throws Exception {
        int id = lancar("2009-02-10", "100", false);
        mover(id, "RESTITUICAO", "2009-02-11", "60").andExpect(status().isCreated());
        mover(id, "ESTORNO", "2009-02-12", "5").andExpect(status().isCreated());
        mvc.perform(get("/api/v1/auditoria/eventos").param("tabela", "receita.movimento_receita").with(papel("ADMINISTRADOR")))
                .andExpect(jsonPath("$.itens[0].objeto").value("Estorno, restituição ou dedução"))
                .andExpect(jsonPath("$.itens[0].tipo").value("ESTORNO"))
                .andExpect(jsonPath("$.itens[0].modulo").value("receita"))
                .andExpect(jsonPath("$.itens[0].motivo").value("Teste"))
                .andExpect(jsonPath("$.itens[1].tipo").value("INCLUSAO"));
    }
}
