package br.gov.sp.defensoria.grp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.UUID;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Módulo de Frota: unidades e serviços, veículos, atestados mensais (locação e aplicativo) e quinzenais
 * (cartão combustível) preenchidos pelas Unidades, revisões e reparos dos veículos próprios e painel do DIM.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ClassificacaoApiIT.Banco.class)
class FrotaApiIT {

    @Autowired
    MockMvc mvc;
    @Autowired
    org.springframework.jdbc.core.JdbcTemplate jdbc;

    static RequestPostProcessor operador() {
        return jwt().jwt(j -> j.subject("operador.frota")).authorities(new SimpleGrantedAuthority("ROLE_OPERADOR"));
    }

    static RequestPostProcessor gestor() {
        return jwt().jwt(j -> j.subject("gestor.frota")).authorities(new SimpleGrantedAuthority("ROLE_GESTOR"));
    }

    static RequestPostProcessor consulta() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_CONSULTA"));
    }

    private ResultActions enviar(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder r,
                                 RequestPostProcessor quem, String corpo) throws Exception {
        return mvc.perform(r.with(quem).contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    private long criar(String url, RequestPostProcessor quem, String corpo) throws Exception {
        String json = enviar(post(url), quem, corpo).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Object id = JsonPath.read(json, "$.id");
        if (id == null) {
            id = JsonPath.read(json, "$.resumo.id");
        }
        return ((Number) id).longValue();
    }

    private long criarAtestado(String corpo) throws Exception {
        String json = enviar(post("/api/v1/frota/atestados"), operador(), corpo).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.resumo.id")).longValue();
    }

    private static String placa() {
        String u = UUID.randomUUID().toString().replaceAll("[^0-9]", "") + "00000";
        String l = UUID.randomUUID().toString().replaceAll("[^a-f]", "").toUpperCase() + "AAA";
        return l.substring(0, 3) + u.charAt(0) + l.charAt(0) + u.substring(1, 3);
    }

    record Cenario(long unidade, long semApp, long locadora, long cartao, long app, long locado, long proprio,
                   String placaLocado) {
    }

    /** A Frota usa as Unidades do cadastro da Defensoria. */
    private long unidadeDefensoria(String nome, String extra) throws Exception {
        return criar("/api/v1/unidades", gestor(), """
                {"nome":"%s","tipo":"UNIDADE",%s"noPortal":false,"inicio":"2020-01-01","motivo":"Teste"}""".formatted(nome, extra));
    }

    private Cenario cenario() throws Exception {
        String s = UUID.randomUUID().toString().substring(0, 6);
        long locadora = criar("/api/v1/frota/empresas", gestor(), """
                {"servico":"LOCACAO","nome":"RG Locações %s","numeroContrato":"012/2025","ativa":true}""".formatted(s));
        long cartao = criar("/api/v1/frota/empresas", gestor(), """
                {"servico":"COMBUSTIVEL","nome":"Link Card %s","ativa":true}""".formatted(s));
        long app = criar("/api/v1/frota/empresas", gestor(), """
                {"servico":"APLICATIVO","nome":"i9 Solutions %s","ativa":true}""".formatted(s));
        long regional = criar("/api/v1/unidades", gestor(), """
                {"regional":true,"nome":"São Carlos %s","inicio":"2020-01-01","motivo":"Teste"}""".formatted(s));
        long unidade = criar("/api/v1/frota/unidades", gestor(), """
                {"unidadeDefensoriaId":%d,"ativa":true,"usaVeiculoProprio":true,"usaLocacao":true,"usaAplicativo":true,"usaCombustivel":true}"""
                .formatted(unidadeDefensoria("Unidade São Carlos " + s, """
                        "sigla":"UNSC","regionalId":%d,"logradouro":"Rua Belarmino","numero":"549",""".formatted(regional))));
        long semApp = criar("/api/v1/frota/unidades", gestor(), """
                {"unidadeDefensoriaId":%d,"ativa":true,"usaLocacao":true}""".formatted(unidadeDefensoria("Unidade Tupã " + s, "")));
        String pl = placa();
        long locado = criar("/api/v1/frota/veiculos", gestor(), """
                {"propriedade":"LOCADO","placa":"%s","marcaModelo":"VW Polo Sense","anoFabricacao":2026,"anoModelo":2026,
                 "combustivel":"FLEX","unidadeId":%d,"locadoraId":%d,"valorMensal":3200.00,"cartaoCombustivel":"0511 0106",
                 "ativo":true}""".formatted(pl, unidade, locadora));
        long proprio = criar("/api/v1/frota/veiculos", gestor(), """
                {"propriedade":"PROPRIO","placa":"%s","marcaModelo":"Chevrolet Spin","combustivel":"FLEX","unidadeId":%d,
                 "kmAtual":10000,"ativo":true}""".formatted(placa(), unidade));
        return new Cenario(unidade, semApp, locadora, cartao, app, locado, proprio, pl);
    }

    @Test
    void cadastrosSoGestorEPlacaValidada() throws Exception {
        Cenario c = cenario();
        enviar(post("/api/v1/frota/unidades"), operador(), "{\"unidadeDefensoriaId\":1,\"ativa\":true}")
                .andExpect(status().isForbidden());
        // nome, sigla, Regional e endereço vêm do cadastro de Unidades; a mesma Unidade não entra duas vezes
        String lista = mvc.perform(get("/api/v1/frota/unidades").with(consulta())).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        String uma = "$[?(@.id == " + c.unidade() + ")]";
        assertThat(JsonPath.<java.util.List<String>>read(lista, uma + ".sigla")).containsExactly("UNSC");
        assertThat(JsonPath.<java.util.List<String>>read(lista, uma + ".endereco")).containsExactly("Rua Belarmino, 549");
        assertThat(JsonPath.<java.util.List<String>>read(lista, uma + ".regional").getFirst()).startsWith("São Carlos");
        int cadastro = JsonPath.<java.util.List<Integer>>read(lista, uma + ".unidadeDefensoriaId").getFirst();
        enviar(post("/api/v1/frota/unidades"), gestor(), "{\"unidadeDefensoriaId\":" + cadastro + "}")
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("já está na Frota")));
        enviar(post("/api/v1/frota/veiculos"), gestor(), """
                {"propriedade":"PROPRIO","placa":"12-ABC","marcaModelo":"X","combustivel":"FLEX","unidadeId":%d,"ativo":true}"""
                .formatted(c.unidade())).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("Placa inválida")));
        enviar(post("/api/v1/frota/veiculos"), gestor(), """
                {"propriedade":"LOCADO","placa":"%s","marcaModelo":"X","combustivel":"FLEX","unidadeId":%d,"ativo":true}"""
                .formatted(placa(), c.unidade())).andExpect(status().isUnprocessableEntity());
        mvc.perform(get("/api/v1/frota/veiculos?unidadeId=" + c.unidade()).with(consulta()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void atestadoDeLocacaoMensalComEnvioEDevolucao() throws Exception {
        Cenario c = cenario();
        YearMonth ym = YearMonth.now(ZoneId.of("America/Sao_Paulo")).minusMonths(1);
        String novo = """
                {"tipo":"LOCACAO","unidadeId":%d,"ano":%d,"mes":%d}""".formatted(c.unidade(), ym.getYear(), ym.getMonthValue());
        long id = criarAtestado(novo);
        mvc.perform(get("/api/v1/frota/atestados/" + id).with(consulta()))
                .andExpect(jsonPath("$.empresaId").value(c.locadora()))
                .andExpect(jsonPath("$.veiculos.length()").value(1))
                .andExpect(jsonPath("$.veiculos[0].valorMensal").value(3200.0))
                .andExpect(jsonPath("$.resumo.prazo").value(ym.plusMonths(1).atDay(10).toString()));
        enviar(post("/api/v1/frota/atestados"), operador(), novo).andExpect(status().isUnprocessableEntity());

        // mudou o dia do prazo: o atestado já aberto guarda o dele e quem ainda não abriu segue a regra
        RegraDeTeste.com(jdbc, "FROTA_PRAZO_LOCACAO", "12", () -> {
            String painel = mvc.perform(get("/api/v1/frota/painel").param("ano", String.valueOf(ym.getYear()))
                    .param("mes", String.valueOf(ym.getMonthValue())).with(consulta())).andReturn().getResponse().getContentAsString();
            assertThat(JsonPath.<java.util.List<String>>read(painel, "$.entregas[?(@.atestadoId == " + id + ")].prazo"))
                    .containsExactly(ym.plusMonths(1).atDay(10).toString());
            assertThat(JsonPath.<java.util.List<String>>read(painel, "$.entregas[?(@.unidadeId == " + c.semApp() + ")].prazo"))
                    .containsExactly(ym.plusMonths(1).atDay(12).toString());
        });

        String dados = """
                {"empresaId":%d,"houveUtilizacao":true,"avaliacao":"SATISFATORIO","responsavelNome":"Paulo Rogério",
                 "responsavelCargo":"Diretor Regional","veiculos":[{"veiculoId":%d,"kmInicial":4379,"kmFinal":%s}]}""";
        enviar(put("/api/v1/frota/atestados/" + id), operador(), dados.formatted(c.locadora(), c.locado(), "4000"))
                .andExpect(status().isUnprocessableEntity());
        enviar(put("/api/v1/frota/atestados/" + id), operador(), dados.formatted(c.locadora(), c.locado(), "5346"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.veiculos[0].kmRodado").value(967));
        mvc.perform(post("/api/v1/frota/atestados/" + id + "/envio").with(operador()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.resumo.situacao").value("ENVIADO"));
        enviar(put("/api/v1/frota/atestados/" + id), operador(), dados.formatted(c.locadora(), c.locado(), "5346"))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(delete("/api/v1/frota/atestados/" + id).with(gestor())).andExpect(status().isUnprocessableEntity());

        // painel do DIM: entregue e com gasto da locação
        String painel = mvc.perform(get("/api/v1/frota/painel?ano=" + ym.getYear() + "&mes=" + ym.getMonthValue())
                .with(consulta())).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<java.util.List<String>>read(painel,
                "$.entregas[?(@.unidadeId == " + c.unidade() + " && @.tipo == 'LOCACAO')].situacao"))
                .containsExactly(LocalDate.now(ZoneId.of("America/Sao_Paulo")).isAfter(ym.plusMonths(1).atDay(10))
                        ? "ENVIADO_COM_ATRASO" : "ENVIADO");
        assertThat(JsonPath.<java.util.List<Object>>read(painel,
                "$.entregas[?(@.unidadeId == " + c.unidade() + " && @.tipo == 'COMBUSTIVEL')]")).hasSize(2);
        assertThat(JsonPath.<java.util.List<Object>>read(painel,
                "$.unidades[?(@.unidadeId == " + c.unidade() + ")].gasto.locacao")).containsExactly(3200.0);

        // Word para assinatura no SEI
        byte[] docx = mvc.perform(get("/api/v1/frota/atestados/" + id + "/documento").with(consulta()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (XWPFWordExtractor x = new XWPFWordExtractor(new XWPFDocument(new ByteArrayInputStream(docx)))) {
            assertThat(x.getText()).contains("ATESTADO DE LOCAÇÃO DE VEÍCULO", c.placaLocado(), "Paulo Rogério", "967 km");
        }

        enviar(post("/api/v1/frota/atestados/" + id + "/devolucao"), operador(), "{\"motivo\":\"x\"}")
                .andExpect(status().isForbidden());
        enviar(post("/api/v1/frota/atestados/" + id + "/devolucao"), gestor(), "{\"motivo\":\"Km final errado\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.resumo.situacao").value("RASCUNHO"))
                .andExpect(jsonPath("$.resumo.devolucaoMotivo").value("Km final errado"));
    }

    @Test
    void unidadeSemOServicoNaoTemAtestado() throws Exception {
        Cenario c = cenario();
        YearMonth ym = YearMonth.now(ZoneId.of("America/Sao_Paulo")).minusMonths(1);
        enviar(post("/api/v1/frota/atestados"), operador(), """
                {"tipo":"APLICATIVO","unidadeId":%d,"ano":%d,"mes":%d}""".formatted(c.semApp(), ym.getYear(), ym.getMonthValue()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("não dispõe")));
        YearMonth futuro = YearMonth.now(ZoneId.of("America/Sao_Paulo")).plusMonths(2);
        enviar(post("/api/v1/frota/atestados"), operador(), """
                {"tipo":"LOCACAO","unidadeId":%d,"ano":%d,"mes":%d}""".formatted(c.unidade(), futuro.getYear(), futuro.getMonthValue()))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void combustivelQuinzenalComPrazosEAbastecimentos() throws Exception {
        Cenario c = cenario();
        YearMonth ym = YearMonth.now(ZoneId.of("America/Sao_Paulo")).minusMonths(1);
        enviar(post("/api/v1/frota/atestados"), operador(), """
                {"tipo":"COMBUSTIVEL","unidadeId":%d,"ano":%d,"mes":%d}""".formatted(c.unidade(), ym.getYear(), ym.getMonthValue()))
                .andExpect(status().isUnprocessableEntity());
        long q1 = criarAtestado("""
                {"tipo":"COMBUSTIVEL","unidadeId":%d,"ano":%d,"mes":%d,"quinzena":1}""".formatted(c.unidade(), ym.getYear(), ym.getMonthValue()));
        long q2 = criarAtestado("""
                {"tipo":"COMBUSTIVEL","unidadeId":%d,"ano":%d,"mes":%d,"quinzena":2}""".formatted(c.unidade(), ym.getYear(), ym.getMonthValue()));
        mvc.perform(get("/api/v1/frota/atestados/" + q1).with(consulta()))
                .andExpect(jsonPath("$.resumo.prazo").value(ym.atDay(20).toString()))
                .andExpect(jsonPath("$.periodoFim").value(ym.atDay(15).toString()));
        mvc.perform(get("/api/v1/frota/atestados/" + q2).with(consulta()))
                .andExpect(jsonPath("$.resumo.prazo").value(ym.plusMonths(1).atDay(5).toString()))
                .andExpect(jsonPath("$.periodoInicio").value(ym.atDay(16).toString()));

        String abastecimento = """
                {"empresaId":%d,"houveUtilizacao":true,"avaliacao":"SATISFATORIO","responsavelNome":"Silvia",
                 "abastecimentos":[{"data":"%s","cupom":"28772","veiculoId":%d,"posto":"Auto Posto Porcino",
                 "hodometro":2631,"combustivel":"ETANOL","litros":29.35,"valor":111.24},
                 {"data":"%s","cupom":"28954","veiculoId":%d,"posto":"Auto Posto Porcino",
                 "hodometro":2836,"combustivel":"ETANOL","litros":21.69,"valor":82.21}]}""";
        // data da 2ª quinzena no atestado da 1ª: recusado
        enviar(put("/api/v1/frota/atestados/" + q1), operador(), abastecimento.formatted(c.cartao(), ym.atDay(7),
                c.locado(), ym.atDay(17), c.locado())).andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("fora do período")));
        // empresa de outro serviço: recusada
        enviar(put("/api/v1/frota/atestados/" + q1), operador(), abastecimento.formatted(c.app(), ym.atDay(7),
                c.locado(), ym.atDay(9), c.locado())).andExpect(status().isUnprocessableEntity());
        enviar(put("/api/v1/frota/atestados/" + q1), operador(), abastecimento.formatted(c.cartao(), ym.atDay(7),
                c.locado(), ym.atDay(9), c.locado())).andExpect(status().isOk())
                .andExpect(jsonPath("$.resumo.valor").value(193.45));
        mvc.perform(post("/api/v1/frota/atestados/" + q1 + "/envio").with(operador())).andExpect(status().isOk());

        // 2ª quinzena sem abastecimento
        enviar(put("/api/v1/frota/atestados/" + q2), operador(), """
                {"empresaId":%d,"houveUtilizacao":false,"responsavelNome":"Silvia"}""".formatted(c.cartao()))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/frota/atestados/" + q2 + "/envio").with(operador())).andExpect(status().isOk());

        String painel = mvc.perform(get("/api/v1/frota/painel?ano=" + ym.getYear() + "&mes=" + ym.getMonthValue())
                .with(consulta())).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<java.util.List<Object>>read(painel,
                "$.unidades[?(@.unidadeId == " + c.unidade() + ")].gasto.combustivel")).containsExactly(193.45);
        // a Unidade ainda não mandou o de aplicativo do mês: aparece como atrasado
        assertThat(JsonPath.<java.util.List<String>>read(painel,
                "$.entregas[?(@.unidadeId == " + c.unidade() + " && @.tipo == 'APLICATIVO')].situacao"))
                .containsExactly(LocalDate.now(ZoneId.of("America/Sao_Paulo")).isAfter(ym.plusMonths(1).atDay(10))
                        ? "ATRASADO" : "PENDENTE");
        // quilometragem do veículo atualizada pelo hodômetro
        mvc.perform(get("/api/v1/frota/veiculos?unidadeId=" + c.unidade() + "&propriedade=LOCADO").with(consulta()))
                .andExpect(jsonPath("$[0].kmAtual").value(2836));
    }

    @Test
    void aplicativoExigeCorridasOuSemUtilizacao() throws Exception {
        Cenario c = cenario();
        YearMonth ym = YearMonth.now(ZoneId.of("America/Sao_Paulo")).minusMonths(1);
        long id = criarAtestado("""
                {"tipo":"APLICATIVO","unidadeId":%d,"ano":%d,"mes":%d}""".formatted(c.unidade(), ym.getYear(), ym.getMonthValue()));
        enviar(put("/api/v1/frota/atestados/" + id), operador(), """
                {"empresaId":%d,"houveUtilizacao":true,"avaliacao":"SATISFATORIO","responsavelNome":"Marcelo"}"""
                .formatted(c.app())).andExpect(status().isOk());
        mvc.perform(post("/api/v1/frota/atestados/" + id + "/envio").with(operador()))
                .andExpect(status().isUnprocessableEntity());
        enviar(put("/api/v1/frota/atestados/" + id), operador(), """
                {"empresaId":%d,"houveUtilizacao":true,"avaliacao":"PARCIALMENTE_SATISFATORIO","responsavelNome":"Marcelo",
                 "corridas":[{"data":"%s","numeroChamado":"61171","solicitante":"Coordenação","passageiro":"Marcelo",
                 "origem":"Unidade","destino":"Shibata Supermercados","justificativa":"correção de nota fiscal","km":3,"valor":18.40}]}"""
                .formatted(c.app(), ym.atDay(19))).andExpect(status().isOk());
        // parcialmente satisfatório pede ocorrência
        mvc.perform(post("/api/v1/frota/atestados/" + id + "/envio").with(operador()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("ocorrências")));
        mvc.perform(delete("/api/v1/frota/atestados/" + id).with(operador())).andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/frota/atestados/" + id).with(gestor())).andExpect(status().isNoContent());
    }

    @Test
    void revisoesEReparosSoDeVeiculoProprio() throws Exception {
        Cenario c = cenario();
        LocalDate hoje = LocalDate.now(ZoneId.of("America/Sao_Paulo"));
        enviar(post("/api/v1/frota/manutencoes"), operador(), """
                {"veiculoId":%d,"tipo":"REVISAO","situacao":"CONCLUIDA","dataEntrada":"%s","dataSaida":"%s",
                 "descricao":"Revisão"}""".formatted(c.locado(), hoje, hoje)).andExpect(status().isUnprocessableEntity());
        long m = criar("/api/v1/frota/manutencoes", operador(), """
                {"veiculoId":%d,"tipo":"REVISAO","situacao":"CONCLUIDA","dataEntrada":"%s","dataSaida":"%s","km":10500,
                 "oficina":"Concessionária","descricao":"Revisão de 10.000 km","valor":850.00,
                 "proximaRevisaoData":"%s","proximaRevisaoKm":11000}"""
                .formatted(c.proprio(), hoje.minusDays(3), hoje, hoje.plusDays(10)));
        String painel = mvc.perform(get("/api/v1/frota/painel").with(consulta())).andReturn().getResponse()
                .getContentAsString();
        assertThat(JsonPath.<java.util.List<String>>read(painel, "$.alertas[?(@.veiculoId == " + c.proprio() + ")].alerta"))
                .anyMatch(a -> a.startsWith("Revisão prevista para"))
                .anyMatch(a -> a.startsWith("Perto do km da revisão"));
        // com avisos menores que o que falta (10 dias e 500 km), nenhum aparece
        RegraDeTeste.com(jdbc, "FROTA_AVISO_REVISAO_DIAS", "9", () -> RegraDeTeste.com(jdbc, "FROTA_AVISO_REVISAO_KM", "499", () -> {
            String semAviso = mvc.perform(get("/api/v1/frota/painel").with(consulta())).andReturn().getResponse()
                    .getContentAsString();
            assertThat(JsonPath.<java.util.List<String>>read(semAviso, "$.alertas[?(@.veiculoId == " + c.proprio() + ")].alerta"))
                    .isEmpty();
        }));
        assertThat(JsonPath.<java.util.List<Object>>read(painel,
                "$.unidades[?(@.unidadeId == " + c.unidade() + ")].gasto.manutencao")).containsExactly(850.0);
        mvc.perform(delete("/api/v1/frota/manutencoes/" + m).with(operador())).andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/frota/manutencoes/" + m).with(gestor())).andExpect(status().isNoContent());
    }
}
