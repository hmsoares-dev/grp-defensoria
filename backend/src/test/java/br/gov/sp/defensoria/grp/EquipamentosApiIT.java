package br.gov.sp.defensoria.grp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import com.jayway.jsonpath.JsonPath;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.concurrent.ThreadLocalRandom;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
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

/** Licenças de software, celulares, modems e os termos de recebimento e de devolução. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ClassificacaoApiIT.Banco.class)
class EquipamentosApiIT {

    private static final String URL = "/api/v1/equipamentos";

    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcTemplate jdbc;

    private static RequestPostProcessor como(String papel) {
        return jwt().jwt(j -> j.subject("equip." + papel.toLowerCase())).authorities(new SimpleGrantedAuthority("ROLE_" + papel));
    }

    private ResultActions enviar(MockHttpServletRequestBuilder r, String corpo) throws Exception {
        return mvc.perform(r.contentType(MediaType.APPLICATION_JSON).content(corpo).with(como("ADMINISTRADOR")));
    }

    private void recusa(MockHttpServletRequestBuilder r, String corpo, String mensagem) throws Exception {
        enviar(r, corpo).andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.detail").value(containsString(mensagem)));
    }

    private long criar(String caminho, String corpo, String id) throws Exception {
        return ((Number) ler(enviar(post(URL + caminho), corpo).andExpect(status().isCreated()), id)).longValue();
    }

    private static <T> T ler(ResultActions r, String caminho) throws Exception {
        return JsonPath.read(r.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8), caminho);
    }

    /** IMEI sorteado, com o algarismo de conferência certo. */
    private static String imei() {
        String n = "35%012d".formatted(ThreadLocalRandom.current().nextLong(1_000_000_000_000L));
        int soma = 0;
        for (int i = 0; i < 14; i++) {
            int v = (n.charAt(i) - '0') * (i % 2 == 0 ? 1 : 2);
            soma += v > 9 ? v - 9 : v;
        }
        return n + (10 - soma % 10) % 10;
    }

    private static String linha() {
        return "119%08d".formatted(ThreadLocalRandom.current().nextInt(100_000_000));
    }

    private static String aparelho(String especie, String imei, String linha) {
        return """
                {"especie":"%s","modelo":"Galaxy A55","imei":"%s","linha":"%s","operadora":"VIVO"}""".formatted(especie, imei, linha);
    }

    private static String entrega(String data, String extra) {
        return """
                {"responsavel":"Ana Lima","matricula":"12345","cargo":"Defensora Pública",%s"dataEntrega":"%s",
                 "acessorios":"Carregador, Cabo USB","estado":"Novo"}""".formatted(extra, data);
    }

    private static String devolucao(String desfecho, String data, String extra) {
        return """
                {"desfecho":"%s","data":"%s","recebedor":"Rui Alves","acessorios":"Carregador","estado":"Usado, em bom estado"%s}"""
                .formatted(desfecho, data, extra);
    }

    @Test
    void cadastroConfereImeiELinha() throws Exception {
        String imei = imei();
        String linha = linha();
        String formatado = imei.substring(0, 6) + "-" + imei.substring(6, 14) + "/" + imei.substring(14);
        long id = criar("/aparelhos", aparelho("CELULAR", formatado, "(11) " + linha.substring(2, 7) + "-" + linha.substring(7)), "$.aparelho.id");
        enviar(get(URL + "/aparelhos/" + id), "").andExpect(jsonPath("$.aparelho.imei").value(imei))
                .andExpect(jsonPath("$.aparelho.linha").value(linha)).andExpect(jsonPath("$.aparelho.operadoraNome").value("Vivo"))
                .andExpect(jsonPath("$.aparelho.situacao").value("DISPONIVEL"));

        String trocado = imei.substring(0, 14) + (imei.charAt(14) == '9' ? '0' : (char) (imei.charAt(14) + 1));
        recusa(post(URL + "/aparelhos"), aparelho("CELULAR", trocado, linha()), "não confere");
        recusa(post(URL + "/aparelhos"), aparelho("CELULAR", "123", linha()), "15 algarismos");
        recusa(post(URL + "/aparelhos"), aparelho("MODEM", imei, linha()), "Já existe um telefone celular com esse IMEI");
        recusa(post(URL + "/aparelhos"), aparelho("MODEM", imei(), linha), "Tire a linha de lá");
        recusa(post(URL + "/aparelhos"), aparelho("MODEM", imei(), "999"), "com DDD");
        recusa(post(URL + "/aparelhos"), aparelho("MODEM", imei(), linha()).replace("VIVO", "INVENTADA"), "operadora na lista");

        // a linha do aparelho baixado pode ir para outro, e então ele não volta com ela
        recusa(put(URL + "/aparelhos/" + id + "/situacao"), "{\"situacao\":\"BAIXADO\"}", "Informe o motivo");
        enviar(put(URL + "/aparelhos/" + id + "/situacao"), "{\"situacao\":\"BAIXADO\",\"motivo\":\"Troca do contrato\"}").andExpect(status().isOk());
        long modem = criar("/aparelhos", aparelho("MODEM", imei(), linha), "$.aparelho.id");
        recusa(put(URL + "/aparelhos/" + id + "/situacao"), "{\"situacao\":\"DISPONIVEL\",\"motivo\":\"Engano\"}", "está no modem");
        enviar(get(URL + "/aparelhos?especie=MODEM"), "").andExpect(jsonPath("$[*].id", hasItem((int) modem)))
                .andExpect(jsonPath("$[*].id", not(hasItem((int) id))));
        recusa(post(URL + "/aparelhos/" + id + "/entregas"), entrega("2026-01-10", ""), "Só o aparelho disponível");
        recusa(put(URL + "/aparelhos/" + modem), aparelho("MODEM", imei, linha), "Já existe um telefone celular com esse IMEI");
        enviar(delete(URL + "/aparelhos/" + modem), "").andExpect(status().isNoContent());
    }

    @Test
    void daEntregaADevolucaoComOsTermos() throws Exception {
        long id = criar("/aparelhos", aparelho("CELULAR", imei(), linha()), "$.aparelho.id");
        String url = URL + "/aparelhos/" + id;
        recusa(post(url + "/entregas"), entrega(LocalDate.now().plusDays(1).toString(), ""), "não pode ser futura");
        recusa(post(url + "/entregas"), entrega("2026-01-10", "").replace("Ana Lima", " "), "Informe o responsável");
        long e = criar("/aparelhos/" + id + "/entregas", entrega("2026-01-10", ""), "$.entregas[0].id");
        String entrega = URL + "/entregas/" + e;
        recusa(post(url + "/entregas"), entrega("2026-02-10", ""), "está com Ana Lima");
        recusa(put(url + "/situacao"), "{\"situacao\":\"BAIXADO\",\"motivo\":\"x\"}", "Registre a devolução");

        ResultActions r = enviar(get(url), "").andExpect(jsonPath("$.aparelho.situacao").value("EM_USO"))
                .andExpect(jsonPath("$.aparelho.atual.responsavel").value("Ana Lima"))
                .andExpect(jsonPath("$.aparelho.faltaSei").value("ATRASADO"));
        String termo = ler(r, "$.entregas[0].termoRecebimento");
        assertThat(termo).startsWith("TERMO DE RECEBIMENTO").contains("Eu, Ana Lima, matrícula 12345", "Modelo: Galaxy A55",
                "Operadora: Vivo", "(11) 9", "em 10/01/2026", "Patrimônio: não consta").doesNotContain("{");

        // corrigir os dados refaz o termo; com o número do SEI, ele não muda mais
        enviar(put(entrega), entrega("2026-01-12", "")).andExpect(jsonPath("$.entregas[0].termoRecebimento").value(containsString("12/01/2026")));
        enviar(put(entrega), entrega("2026-01-12", "\"sei\":\"0012345\",")).andExpect(jsonPath("$.aparelho.faltaSei").value((Object) null));
        enviar(put(entrega), entrega("2026-01-13", "\"sei\":\"0012345\","))
                .andExpect(jsonPath("$.entregas[0].dataEntrega").value("2026-01-13"))
                .andExpect(jsonPath("$.entregas[0].termoRecebimento").value(containsString("12/01/2026")));
        byte[] word = enviar(get(entrega + "/termo-recebimento"), "").andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (XWPFWordExtractor x = new XWPFWordExtractor(new XWPFDocument(new ByteArrayInputStream(word)))) {
            assertThat(x.getText()).contains("Eu, Ana Lima", "Comprometo-me a:");
        }
        enviar(get(entrega + "/termo-devolucao"), "").andExpect(status().isNotFound());

        recusa(post(entrega + "/devolucao"), devolucao("DEVOLVIDO", "2026-01-01", ",\"destino\":\"DISPONIVEL\""), "anterior à entrega");
        recusa(post(entrega + "/devolucao"), devolucao("DEVOLVIDO", "2026-03-01", ""), "Escolha como o aparelho fica");
        recusa(post(entrega + "/devolucao"), devolucao("DEVOLVIDO", "2026-03-01", ",\"destino\":\"DISPONIVEL\"").replace("Rui Alves", ""), "quem recebeu");
        enviar(post(entrega + "/devolucao"), devolucao("DEVOLVIDO", "2026-03-01", ",\"destino\":\"DISPONIVEL\"")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.aparelho.situacao").value("DISPONIVEL")).andExpect(jsonPath("$.aparelho.atual").value((Object) null))
                .andExpect(jsonPath("$.entregas[0].faltaSeiDevolucao").value("ATRASADO"))
                .andExpect(jsonPath("$.entregas[0].termoDevolucao").value(containsString("Recebido por: Rui Alves")));
        recusa(delete(entrega), "", "já foi encerrada");
        enviar(put(entrega + "/devolucao"), devolucao("DEVOLVIDO", "2026-03-02", ",\"sei\":\"0099\""))
                .andExpect(jsonPath("$.aparelho.faltaSei").value((Object) null))
                .andExpect(jsonPath("$.entregas[0].termoDevolucao").value(containsString("02/03/2026")));

        recusa(post(url + "/entregas"), entrega("2026-02-20", ""), "não pode ser anterior à devolução");
        long segunda = criar("/aparelhos/" + id + "/entregas", entrega("2026-03-05", "").replace("Ana Lima", "Bia Reis"), "$.entregas[0].id");
        recusa(delete(entrega + "/devolucao"), "", "entregue de novo");
        recusa(delete(url), "", "tem histórico");
        // entrega registrada por engano
        enviar(delete(URL + "/entregas/" + segunda), "").andExpect(status().isNoContent());
        enviar(delete(entrega + "/devolucao"), "").andExpect(status().isNoContent());
        enviar(get(url), "").andExpect(jsonPath("$.aparelho.situacao").value("EM_USO")).andExpect(jsonPath("$.entregas", hasSize(1)))
                .andExpect(jsonPath("$.entregas[0].termoDevolucao").value((Object) null));

        recusa(post(entrega + "/devolucao"), devolucao("EXTRAVIADO", "2026-04-01", ""), "boletim de ocorrência");
        enviar(post(entrega + "/devolucao"), devolucao("EXTRAVIADO", "2026-04-01", ",\"observacao\":\"Furto, BO 123/2026\""))
                .andExpect(jsonPath("$.aparelho.situacao").value("EXTRAVIADO")).andExpect(jsonPath("$.aparelho.motivoSituacao").value("Furto, BO 123/2026"))
                .andExpect(jsonPath("$.entregas[0].termoDevolucao").value((Object) null)).andExpect(jsonPath("$.aparelho.faltaSei").value((Object) null));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM comum.evento_auditoria WHERE modulo = 'equipamentos'", Long.class)).isPositive();
    }

    @Test
    void licencasComSaldo() throws Exception {
        String licenca = """
                {"produto":"Pacote de escritório","fabricante":"Fabricante","tipo":"ASSINATURA","quantidade":%d,"inicio":"2026-01-01","fim":"%s"}""";
        LocalDate hoje = LocalDate.now();
        recusa(post(URL + "/licencas"), licenca.formatted(0, "2027-01-01"), "quantas licenças");
        recusa(post(URL + "/licencas"), licenca.formatted(3, "2025-01-01"), "fim da validade");
        long id = criar("/licencas", licenca.formatted(3, hoje.plusDays(30)), "$.licenca.id");
        String url = URL + "/licencas/" + id;
        long unidade = jdbc.queryForObject("SELECT min(id) FROM unidades.unidade_atual WHERE NOT eh_regional", Long.class);
        String para = "{\"responsavel\":\"%s\",\"unidadeId\":%s,\"dataEntrega\":\"2026-02-01\",\"quantidade\":%d,\"conta\":\"ana@exemplo\"}";
        recusa(post(url + "/distribuicoes"), para.formatted("", "null", 1), "responsável ou a Unidade");
        long ana = criar("/licencas/" + id + "/distribuicoes", para.formatted("Ana Lima", "null", 1), "$.distribuicoes[0].id");
        enviar(post(url + "/distribuicoes"), para.formatted("", unidade, 2)).andExpect(jsonPath("$.licenca.saldo").value(0));
        recusa(post(url + "/distribuicoes"), para.formatted("Rui", "null", 1), "Não há licenças suficientes");
        recusa(put(url), licenca.formatted(2, "2027-01-01"), "Já há 3 licenças distribuídas");
        recusa(put(URL + "/licencas/distribuicoes/" + ana), para.formatted("Ana Lima", "null", 2), "Não há licenças suficientes");
        enviar(get(URL + "/licencas"), "").andExpect(jsonPath("$[?(@.id == " + id + ")].validade").value(hasItem("VENCENDO")))
                .andExpect(jsonPath("$[?(@.id == " + id + ")].com[*]").value(hasItem("ana@exemplo")));

        recusa(put(URL + "/licencas/distribuicoes/" + ana + "/retirada"), "{\"data\":\"2026-01-01\"}", "anterior à entrega");
        enviar(put(URL + "/licencas/distribuicoes/" + ana + "/retirada"), "{\"data\":\"2026-03-01\",\"motivo\":\"Desligamento\"}")
                .andExpect(jsonPath("$.licenca.saldo").value(1)).andExpect(jsonPath("$.distribuicoes[1].motivoRetirada").value("Desligamento"));
        criar("/licencas/" + id + "/distribuicoes", para.formatted("Rui", "null", 1), "$.licenca.id");
        recusa(delete(URL + "/licencas/distribuicoes/" + ana + "/retirada"), "", "Não há licenças suficientes");
        enviar(delete(URL + "/licencas/distribuicoes/" + ana), "").andExpect(status().isNoContent());
        recusa(delete(url), "", "tem histórico");
    }

    @Test
    void modeloDoTermoFicaEmTabelas() throws Exception {
        // o texto da migração é o mesmo do código
        for (RegraSistema r : new RegraSistema[] {RegraSistema.EQUIPAMENTO_TERMO_RECEBIMENTO, RegraSistema.EQUIPAMENTO_TERMO_DEVOLUCAO}) {
            assertThat(jdbc.queryForObject("SELECT valor FROM comum.regra_vigencia WHERE regra = ? AND inicio = DATE '2000-01-01'", String.class, r.name()))
                    .isEqualTo(r.padrao());
        }
        String regra = "/api/v1/regras-sistema/EQUIPAMENTO_TERMO_DEVOLUCAO";
        String mudanca = "{\"valor\":\"%s\",\"inicio\":\"" + LocalDate.now() + "\",\"motivo\":\"Orientação jurídica\"}";
        recusa(post(regra + "/vigencias"), mudanca.formatted("Devolvido por {nome}"), "{nome}");
        recusa(post(regra + "/vigencias"), mudanca.formatted("Devolvido por {responsavel"), "chave sem par");
        enviar(post(regra + "/vigencias"), mudanca.formatted("TERMO\\nDevolvido por {responsavel}")).andExpect(status().isCreated());
        // erro de escrita pode ser corrigido no mesmo dia
        enviar(post(regra + "/vigencias"), mudanca.formatted("TERMO NOVO\\nDevolvido por {responsavel}\\n{cargo}")).andExpect(status().isCreated());

        long id = criar("/aparelhos", aparelho("MODEM", imei(), linha()), "$.aparelho.id");
        long e = criar("/aparelhos/" + id + "/entregas", entrega("2026-01-10", "").replace("Defensora Pública", ""), "$.entregas[0].id");
        enviar(post(URL + "/entregas/" + e + "/devolucao"), devolucao("DEVOLVIDO", LocalDate.now().toString(), ",\"destino\":\"MANUTENCAO\""))
                .andExpect(jsonPath("$.entregas[0].termoDevolucao").value("TERMO NOVO\nDevolvido por Ana Lima"))
                .andExpect(jsonPath("$.aparelho.situacao").value("MANUTENCAO"));
        // devolução de antes da mudança usa o modelo da época
        enviar(put(URL + "/entregas/" + e + "/devolucao"), devolucao("DEVOLVIDO", "2026-02-10", ""))
                .andExpect(jsonPath("$.entregas[0].termoDevolucao").value(containsString("TERMO DE DEVOLUÇÃO DE EQUIPAMENTO")));
    }

    @Test
    void quemPodeUsar() throws Exception {
        String corpo = aparelho("CELULAR", imei(), linha());
        mvc.perform(get(URL + "/aparelhos?especie=CELULAR").with(como("CONSULTA"))).andExpect(status().isOk());
        mvc.perform(post(URL + "/aparelhos").contentType(MediaType.APPLICATION_JSON).content(corpo).with(como("CONSULTA"))).andExpect(status().isForbidden());
        mvc.perform(get(URL + "/licencas").with(como("OPERADOR"))).andExpect(status().isForbidden());
        mvc.perform(post(URL + "/aparelhos").contentType(MediaType.APPLICATION_JSON).content(corpo).with(como("GESTOR"))).andExpect(status().isCreated());
    }
}
