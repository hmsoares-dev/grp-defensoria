package br.gov.sp.defensoria.grp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Apontamentos do TCE-SP, pedidos extraordinários e prestação de contas anual. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ClassificacaoApiIT.Banco.class)
class ControleInternoApiIT {

    private static final String URL = "/api/v1/controle-interno";

    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcTemplate jdbc;

    private static RequestPostProcessor como(String papel) {
        return jwt().jwt(j -> j.subject("controle." + papel.toLowerCase())).authorities(new SimpleGrantedAuthority("ROLE_" + papel));
    }

    private ResultActions enviar(MockHttpServletRequestBuilder r, String corpo) throws Exception {
        return mvc.perform(r.contentType(MediaType.APPLICATION_JSON).content(corpo).with(como("ADMINISTRADOR")));
    }

    private void recusa(MockHttpServletRequestBuilder r, String corpo, String mensagem) throws Exception {
        enviar(r, corpo).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.detail").value(containsString(mensagem)));
    }

    private long criar(String caminho, String corpo, String id) throws Exception {
        return ((Number) JsonPath.read(enviar(post(URL + caminho), corpo).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8), id)).longValue();
    }

    private static String numero() {
        return "%d.989.24-2".formatted(ThreadLocalRandom.current().nextInt(1000, 999999));
    }

    private static String processo(String numero) {
        return """
                {"numero":"%s","tipo":"CONTAS_ANUAIS","exercicio":2024,"assunto":"Contas anuais da Defensoria",
                 "resultado":"REGULAR_RECOMENDACAO","dataDecisao":"2025-11-11","link":"https://www.tce.sp.gov.br"}""".formatted(numero);
    }

    private long processo() throws Exception {
        return criar("/processos", processo(numero()), "$.processo.id");
    }

    private static String apontamento(long processo, String extra) {
        return """
                {"especie":"APONTAMENTO","processoId":%d,"titulo":"Teto","descricao":"Pagamentos acima do teto","tipo":"RECOMENDACAO",
                 "assunto":"PESSOAL","documento":"VOTO",%s"dataDocumento":"2025-11-11"}""".formatted(processo, extra);
    }

    private long novoApontamento(long processo, String extra) throws Exception {
        return criar("/registros", apontamento(processo, extra), "$.registro.id");
    }

    @Test
    void processoComNumeroPadronizadoESemRepetir() throws Exception {
        String n = numero();
        long id = criar("/processos", processo(n), "$.processo.id");
        String oficial = "TC-%06d.989.24-2".formatted(Integer.parseInt(n.substring(0, n.indexOf('.'))));
        enviar(get(URL + "/processos/" + id), "").andExpect(jsonPath("$.processo.numero").value(oficial))
                .andExpect(jsonPath("$.processo.resultadoNome").value("Regular com recomendação"));
        recusa(post(URL + "/processos"), processo("tc-" + n), "já está cadastrado");
        recusa(post(URL + "/processos"), processo("123"), "Informe o número do processo");
        recusa(post(URL + "/processos"), processo(numero()).replace("\"CONTAS_ANUAIS\"", "\"INVENTADO\""), "tipo do processo");
        recusa(post(URL + "/processos"), processo(numero()).replace("https://", "javascript:"), "https://");
        // o próprio processo pode ser gravado de novo; com apontamento, não é excluído
        enviar(put(URL + "/processos/" + id), processo(n)).andExpect(status().isOk());
        long a = novoApontamento(id, "");
        recusa(delete(URL + "/processos/" + id), "", "tem apontamentos");
        enviar(delete(URL + "/registros/" + a), "").andExpect(status().isNoContent());
        enviar(delete(URL + "/processos/" + id), "").andExpect(status().isNoContent());
    }

    @Test
    void apontamentoDoPrazoAoAtendimento() throws Exception {
        long processo = processo();
        LocalDate hoje = LocalDate.now();
        long id = novoApontamento(processo, "\"prazo\":\"%s\",".formatted(hoje.plusDays(5)));
        String url = URL + "/registros/" + id;
        enviar(get(url), "").andExpect(jsonPath("$.registro.situacaoPrazo").value("VENCENDO"))
                .andExpect(jsonPath("$.registro.tipoNome").value("Recomendação"))
                .andExpect(jsonPath("$.historico", hasSize(1)));
        enviar(put(url), apontamento(processo, "\"prazo\":\"%s\",".formatted(hoje.plusDays(40))))
                .andExpect(jsonPath("$.registro.situacaoPrazo").value("NO_PRAZO"))
                .andExpect(jsonPath("$.historico[0].observacao").value(containsString("Prazo alterado de")));
        enviar(put(url), apontamento(processo, "\"prazo\":\"%s\",".formatted(hoje.minusDays(1))))
                .andExpect(jsonPath("$.registro.situacaoPrazo").value("VENCIDO"));

        String atendido = "{\"situacao\":\"ATENDIDO\",\"observacao\":\"Cálculo corrigido\"}";
        recusa(put(url + "/situacao"), "{\"situacao\":\"RESPONDIDO\"}", "protocolo da resposta");
        recusa(put(url + "/situacao"), "{\"situacao\":\"ATENDIDO\"}", "providência concluída");
        recusa(put(url + "/situacao"), atendido, "providência concluída");
        String providencia = "{\"descricao\":\"Corrigir o cálculo\",\"responsavel\":\"DRH\",\"prazo\":\"%s\"%s}";
        long p = criar("/registros/" + id + "/providencias", providencia.formatted(hoje, ""), "$.providencias[0].id");
        recusa(put(url + "/providencias/" + p), providencia.formatted(hoje, ",\"concluidaEm\":\"" + hoje.plusDays(1) + "\""), "não pode ser futura");
        enviar(put(url + "/providencias/" + p), providencia.formatted(hoje, ",\"concluidaEm\":\"" + hoje + "\""))
                .andExpect(jsonPath("$.registro.providenciasConcluidas").value(1));
        enviar(put(url + "/situacao"), atendido).andExpect(status().isOk())
                .andExpect(jsonPath("$.registro.situacaoPrazo").value((Object) null))
                .andExpect(jsonPath("$.historico[0].situacao").value("ATENDIDO"));
        recusa(delete(url + "/providencias/" + p), "", "encerrado");
        recusa(put(url + "/situacao"), "{\"situacao\":\"EM_ANDAMENTO\"}", "por que foi reaberto");

        assertThat(jdbc.queryForObject("SELECT count(*) FROM comum.evento_auditoria WHERE modulo = 'controle-interno'", Long.class)).isPositive();
    }

    @Test
    void apontamentoQueSeRepete() throws Exception {
        long processo = processo();
        long primeiro = novoApontamento(processo, "");
        long segundo = novoApontamento(processo(), "\"anteriorId\":" + primeiro + ",");
        enviar(get(URL + "/registros/" + segundo), "").andExpect(jsonPath("$.repete.id").value((int) primeiro));
        enviar(get(URL + "/registros/" + primeiro), "").andExpect(jsonPath("$.repetidoPor[0].id").value((int) segundo));
        recusa(put(URL + "/registros/" + primeiro), apontamento(processo, "\"anteriorId\":" + segundo + ","), "não pode repetir");
        recusa(delete(URL + "/registros/" + primeiro), "", "Outro apontamento repete este");
        recusa(post(URL + "/registros"), apontamento(processo, "\"anteriorId\":999999999,"), "apontamento anterior");
        recusa(post(URL + "/registros"), apontamento(processo, "").replace("\"processoId\":" + processo + ",", ""), "Escolha o processo");
    }

    @Test
    void pedidoExtraordinarioEPrazoSugerido() throws Exception {
        // 15 dias úteis depois de quinta, 1/10/2026, com o feriado de 12/10
        enviar(get(URL + "/prazo-sugerido?ciencia=2026-10-01"), "").andExpect(jsonPath("$.prazo").value("2026-10-23"));
        String pedido = """
                {"especie":"PEDIDO","orgao":"TCE_SP","titulo":"Folha de agosto","descricao":"Enviar a folha","tipo":"DOCUMENTOS",
                 "assunto":"PESSOAL","numeroDocumento":"Requisição 12/2026","dataDocumento":"2026-10-01","dataCiencia":"2026-10-02","prazo":"%s"}""";
        recusa(post(URL + "/registros"), pedido.formatted("2026-10-01"), "do recebimento");
        recusa(post(URL + "/registros"), pedido.formatted("2026-10-23").replace("TCE_SP", "X"), "quem fez o pedido");
        long id = criar("/registros", pedido.formatted("2026-10-23"), "$.registro.id");
        enviar(get(URL + "/registros?especie=PEDIDO"), "").andExpect(jsonPath("$[*].id", hasItem((int) id)));
        // o pedido não exige providência para ser atendido
        enviar(put(URL + "/registros/" + id + "/situacao"), "{\"situacao\":\"ATENDIDO\",\"observacao\":\"Ofício 45/2026\"}").andExpect(status().isOk());

        var pdf = new MockMultipartFile("arquivo", "oficio.pdf", "application/pdf", "%PDF-1.4 teste".getBytes());
        mvc.perform(multipart(URL + "/arquivos").file(pdf).param("dono", "REGISTRO").param("donoId", "" + id).with(como("ADMINISTRADOR")))
                .andExpect(status().isCreated());
        var html = new MockMultipartFile("arquivo", "oficio.html", "text/html", "<p>".getBytes());
        mvc.perform(multipart(URL + "/arquivos").file(html).param("dono", "REGISTRO").param("donoId", "" + id).with(como("ADMINISTRADOR")))
                .andExpect(status().isUnprocessableContent());
        int arquivo = JsonPath.read(enviar(get(URL + "/registros/" + id), "").andExpect(jsonPath("$.arquivos", hasSize(1)))
                .andReturn().getResponse().getContentAsString(), "$.arquivos[0].id");
        enviar(get(URL + "/arquivos/" + arquivo), "").andExpect(status().isOk());
        enviar(delete(URL + "/registros/" + id), "").andExpect(status().isNoContent());
        enviar(get(URL + "/arquivos/" + arquivo), "").andExpect(status().isNotFound());
    }

    @Test
    void prestacaoDeContasDoInicioAoEnvio() throws Exception {
        long ug = jdbc.queryForObject("SELECT min(id) FROM comum.unidade_gestora WHERE ativa", Long.class);
        String inicio = "{\"exercicio\":2025,\"unidadeGestoraId\":" + ug + "}";
        long id = criar("/prestacoes", inicio, "$.prestacao.id");
        String url = URL + "/prestacoes/" + id;
        recusa(post(URL + "/prestacoes"), inicio, "já foi iniciada");
        String json = enviar(get(url), "").andExpect(jsonPath("$.prestacao.prazo").value("2026-01-31"))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        List<Integer> itens = JsonPath.read(json, "$.itens[*].id");
        assertThat(itens).hasSize(17);

        String envio = "{\"data\":\"2026-01-30\",\"protocolo\":\"Recibo 123\"}";
        recusa(put(url + "/envio"), envio, "Faltam 17 documentos");
        recusa(put(url + "/itens/" + itens.getFirst()), "{\"situacao\":\"NAO_SE_APLICA\"}", "não se aplica");
        for (int item : itens) {
            enviar(put(url + "/itens/" + item), "{\"situacao\":\"PRONTO\",\"responsavel\":\"DOF\"}").andExpect(status().isOk());
        }
        long extra = criar("/prestacoes/" + id + "/itens", "{\"nome\":\"Ofício de encaminhamento\"}", "$.itens[17].id");
        recusa(put(url + "/envio"), envio, "Falta 1 documento");
        enviar(delete(url + "/itens/" + extra), "").andExpect(status().isNoContent());
        enviar(put(url + "/envio"), envio).andExpect(jsonPath("$.prestacao.enviadaEm").value("2026-01-30"))
                .andExpect(jsonPath("$.prestacao.situacaoPrazo").value((Object) null));
        recusa(put(url + "/itens/" + itens.getFirst()), "{\"situacao\":\"PENDENTE\"}", "já foi enviada");
        recusa(delete(url), "", "já foi enviada");
        recusa(put(url + "/reabertura"), "{\"motivo\":\" \"}", "motivo");
        enviar(put(url + "/reabertura"), "{\"motivo\":\"Tribunal pediu correção\"}").andExpect(jsonPath("$.prestacao.enviadaEm").value((Object) null));
        enviar(delete(url), "").andExpect(status().isNoContent());
    }

    @Test
    void quemPodeUsar() throws Exception {
        String corpo = processo(numero());
        mvc.perform(get(URL + "/processos").with(como("GESTOR"))).andExpect(status().isOk());
        mvc.perform(post(URL + "/processos").contentType(MediaType.APPLICATION_JSON).content(corpo).with(como("GESTOR"))).andExpect(status().isForbidden());
        mvc.perform(get(URL + "/processos").with(como("OPERADOR"))).andExpect(status().isForbidden());
        mvc.perform(post(URL + "/processos").contentType(MediaType.APPLICATION_JSON).content(corpo).with(como("AUDITORIA"))).andExpect(status().isCreated());
    }
}
