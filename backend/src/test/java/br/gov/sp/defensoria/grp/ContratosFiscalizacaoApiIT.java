package br.gov.sp.defensoria.grp;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.List;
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

/** Contratos: gestor e fiscais por vigência, ocorrências, IMR e glosas, ateste de faturas e processos sancionatórios. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ClassificacaoApiIT.Banco.class)
class ContratosFiscalizacaoApiIT {

    @Autowired
    MockMvc mvc;

    static RequestPostProcessor operador() {
        return jwt().jwt(j -> j.subject("fiscal.operador")).authorities(new SimpleGrantedAuthority("ROLE_OPERADOR"));
    }

    static RequestPostProcessor administrador() {
        return jwt().jwt(j -> j.subject("admin.fiscalizacao")).authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR"));
    }

    static RequestPostProcessor diretor() {
        return jwt().jwt(j -> j.subject("diretora.contratos"))
                .authorities(new SimpleGrantedAuthority("ROLE_DIRETOR_CONTRATOS"));
    }

    static RequestPostProcessor consulta() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_CONSULTA"));
    }

    private ResultActions enviar(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder req,
                                 RequestPostProcessor quem, String corpo) throws Exception {
        return mvc.perform(req.with(quem).contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    private long criar(String url, RequestPostProcessor quem, String corpo) throws Exception {
        String json = enviar(post(url), quem, corpo).andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString();
        return ((Integer) JsonPath.read(json, "$.id")).longValue();
    }

    private void recusa(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder req, String corpo,
                        String trecho) throws Exception {
        enviar(req, operador(), corpo).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail", containsString(trecho)));
    }

    private long idUg(String codigo) throws Exception {
        String json = mvc.perform(get("/api/v1/unidades-gestoras").with(consulta())).andReturn().getResponse()
                .getContentAsString();
        List<Integer> ids = JsonPath.read(json, "$[?(@.codigo == '" + codigo + "')].id");
        return ids.getFirst();
    }

    private long contrato(int numero, long fornecedorId) throws Exception {
        return criar("/api/v1/contratos", operador(), """
                {"unidadeGestoraId":%d,"numero":%d,"ano":2026,"processoAdministrativo":"2026/0007711",
                 "situacao":"EM_EXECUCAO","objeto":"Limpeza predial","formaContratacao":"DISPENSA",
                 "valorOriginal":120000.00,"dataInicioVigencia":"2026-01-01","prazoVigencia":24,
                 "unidadePrazo":"MESES","fornecedorIds":[%d]}
                """.formatted(idUg("420101"), numero, fornecedorId));
    }

    private String designacao(String papel, String nome, String inicio, String fim) {
        return """
                {"papel":"%s","nome":"%s","atoDesignacao":"Portaria DPG 10/2026","dataInicio":"%s"%s}
                """.formatted(papel, nome, inicio, fim == null ? "" : ",\"dataFim\":\"" + fim + "\"");
    }

    @Test
    void designacaoPorVigenciaOcorrenciasImrAtesteESancoes() throws Exception {
        long f = criar("/api/v1/fornecedores", operador(), """
                {"tipoPessoa":"JURIDICA","documento":"73.194.826/0001-02","nome":"Limpa Tudo Ltda"}""");
        long outro = criar("/api/v1/fornecedores", operador(), """
                {"tipoPessoa":"JURIDICA","documento":"58.204.739/0001-03","nome":"Outro Ltda"}""");
        long c = contrato(9101, f);
        String base = "/api/v1/contratos/" + c;

        // ---- Gestor e fiscais por vigência ----
        long gestorAntigo = criar(base + "/responsaveis", operador(),
                designacao("GESTOR", "Ana Gestora", "2026-01-01", null));
        recusa(post(base + "/responsaveis"), designacao("GESTOR", "Bruno Gestor", "2026-06-01", null),
                "Já há gestor designado nesse período");
        enviar(put("/api/v1/responsaveis/" + gestorAntigo), operador(),
                designacao("GESTOR", "Ana Gestora", "2026-01-01", "2026-05-31")).andExpect(status().isOk());
        long gestor = criar(base + "/responsaveis", operador(), designacao("GESTOR", "Bruno Gestor", "2026-06-01", null));
        long substituto = criar(base + "/responsaveis", operador(), """
                {"papel":"GESTOR","substituto":true,"nome":"Carla Substituta","dataInicio":"2026-06-01"}""");
        long fiscalTec = criar(base + "/responsaveis", operador(),
                designacao("FISCAL_TECNICO", "Diego Técnico", "2026-01-01", null));
        long fiscalAdm = criar(base + "/responsaveis", operador(),
                designacao("FISCAL_ADMINISTRATIVO", "Eva Administrativa", "2026-01-01", null));
        criar(base + "/responsaveis", operador(), designacao("FISCAL_SETORIAL", "Fábio Setorial", "2026-01-01", null));
        criar(base + "/responsaveis", operador(), designacao("FISCAL_SETORIAL", "Gabi Setorial", "2026-01-01", null));
        mvc.perform(get(base + "/responsaveis").with(consulta()))
                .andExpect(jsonPath("$", hasSize(7)))
                .andExpect(jsonPath("$[?(@.id == " + gestorAntigo + ")].vigente").value(false))
                .andExpect(jsonPath("$[?(@.id == " + substituto + ")].descricaoPapel").value("Gestor (substituto)"));
        mvc.perform(post(base + "/responsaveis").with(operador()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"papel\":\"GESTOR\",\"nome\":\"Sem início\"}")).andExpect(status().isBadRequest());

        // ---- Ocorrências ----
        String ocorrencia = """
                {"tipo":"NOTIFICACAO","gravidade":"MEDIA","dataOcorrencia":"%s","assunto":"Falta de posto",
                 "descricao":"Posto do 3º andar descoberto das 8h às 12h.","responsavelId":%d,
                 "prazoRegularizacao":"2026-11-10"}""";
        recusa(post(base + "/ocorrencias"), ocorrencia.formatted("2026-11-03", gestorAntigo), "não estava designado");
        recusa(post(base + "/ocorrencias"), ocorrencia.formatted("2099-01-01", fiscalTec), "não pode ser futura");
        long oc1 = criar(base + "/ocorrencias", operador(), ocorrencia.formatted("2026-11-03", fiscalTec));
        long oc2 = criar(base + "/ocorrencias", operador(), ocorrencia.formatted("2026-11-05", fiscalAdm));
        mvc.perform(get(base + "/ocorrencias").with(consulta()))
                .andExpect(jsonPath("$[0].numeroFormatado").value("002"))
                .andExpect(jsonPath("$[1].situacao").value("ABERTA"))
                .andExpect(jsonPath("$[1].prazoVencido").value(true));
        recusa(put("/api/v1/ocorrencias/" + oc2), ocorrencia.formatted("2026-11-05", fiscalAdm)
                .replace("}", ",\"situacao\":\"REGULARIZADA\"}"), "Informe a data em que");
        enviar(put("/api/v1/ocorrencias/" + oc2), operador(), ocorrencia.formatted("2026-11-05", fiscalAdm)
                .replace("}", ",\"situacao\":\"REGULARIZADA\",\"dataEncerramento\":\"2026-11-08\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.situacao").value("REGULARIZADA"));

        // Sem designação: só o Administrador e a Direção do Departamento de Contratos
        String pelaDirecao = """
                {"tipo":"OCORRENCIA","gravidade":"LEVE","dataOcorrencia":"2026-11-20","assunto":"Vistoria da direção",
                 "descricao":"Uniformes incompletos.","pelaDirecao":true}""";
        recusa(post(base + "/ocorrencias"), pelaDirecao, "Só o gestor ou fiscal designado");
        recusa(post(base + "/ocorrencias"), pelaDirecao.replace(",\"pelaDirecao\":true", ""), "Informe o gestor ou fiscal");
        enviar(post(base + "/ocorrencias"), diretor(), pelaDirecao).andExpect(status().isCreated())
                .andExpect(jsonPath("$.responsavel").isEmpty())
                .andExpect(jsonPath("$.registradoPorDirecao").value("diretora.contratos"));
        long oc3 = criar(base + "/ocorrencias", administrador(), pelaDirecao);
        // Outra pessoa altera e o autor continua o mesmo
        enviar(put("/api/v1/ocorrencias/" + oc3), operador(), pelaDirecao.replace("}",
                ",\"situacao\":\"REGULARIZADA\",\"dataEncerramento\":\"2026-11-21\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.registradoPorDirecao").value("admin.fiscalizacao"));

        // ---- IMR ----
        String faixas = """
                [{"de":95,"percentualGlosa":0},{"de":90,"ate":94.9999,"percentualGlosa":2},{"ate":89.9999,"percentualGlosa":5}]""";
        recusa(post(base + "/indicadores-imr"), """
                {"nome":"Sobreposto","meta":"x","faixas":[{"de":90,"percentualGlosa":0},{"de":80,"ate":95,"percentualGlosa":1}]}""",
                "se sobrepõem");
        long ind1 = criar(base + "/indicadores-imr", operador(), """
                {"nome":"Postos cobertos","meta":"≥ 95%% das horas","unidadeMedida":"%%","faixas":%s}""".formatted(faixas));
        long ind2 = criar(base + "/indicadores-imr", operador(), """
                {"nome":"Chamados no prazo","meta":"≥ 95%%","faixas":%s}""".formatted(faixas));
        enviar(put(base + "/imr"), operador(), "{\"glosaMaximaPercentual\":5}")
                .andExpect(jsonPath("$.indicadores", hasSize(2)));

        // ---- Ateste ----
        String ateste = """
                {"competencia":"2026-11-01","tipoDocumento":"NOTA_FISCAL","numeroDocumento":"NF 881",
                 "dataEmissao":"2026-12-02","valorDocumento":10000.00,"glosaAdicional":100.00,
                 "motivoGlosaAdicional":"Material não entregue","responsavelId":%d,"dataAteste":"2026-12-05",
                 "resultados":[{"indicadorId":%d,"resultado":92},{"indicadorId":%d,"resultado":%s}]}""";
        long at = criar(base + "/atestes", operador(), ateste.formatted(gestorAntigo, ind1, ind2, "null"));
        mvc.perform(get("/api/v1/atestes/" + at).with(consulta()))
                .andExpect(jsonPath("$.percentualGlosaImr").value(2.0))
                .andExpect(jsonPath("$.valorAtestado").value(9700.00));
        recusa(post("/api/v1/atestes/" + at + "/atestado"), "", "não estava designado");
        enviar(put("/api/v1/atestes/" + at), operador(), ateste.formatted(gestor, ind1, ind2, "null"))
                .andExpect(status().isOk());
        recusa(post("/api/v1/atestes/" + at + "/atestado"), "", "Falta o resultado do indicador \"Chamados no prazo\"");
        enviar(put("/api/v1/atestes/" + at), operador(), ateste.formatted(gestor, ind1, ind2, "80"))
                .andExpect(jsonPath("$.percentualGlosaImr").value(5.0))
                .andExpect(jsonPath("$.valorGlosaImr").value(500.00))
                .andExpect(jsonPath("$.valorAtestado").value(9400.00));
        enviar(post("/api/v1/atestes/" + at + "/atestado"), operador(), "")
                .andExpect(status().isOk()).andExpect(jsonPath("$.situacao").value("ATESTADO"));
        recusa(put("/api/v1/atestes/" + at), ateste.formatted(gestor, ind1, ind2, "80"), "já atestada");
        recusa(put("/api/v1/indicadores-imr/" + ind1), """
                {"nome":"Postos cobertos","meta":"x","faixas":[{"percentualGlosa":1}]}""", "as faixas não podem mudar");
        enviar(post("/api/v1/atestes/" + at + "/reabertura"), operador(), "").andExpect(status().isForbidden());
        enviar(post("/api/v1/atestes/" + at + "/reabertura"), administrador(), "")
                .andExpect(jsonPath("$.situacao").value("RASCUNHO"));
        enviar(post("/api/v1/atestes/" + at + "/atestado"), operador(), "").andExpect(status().isOk());

        // ---- Processo sancionatório ----
        String processo = """
                {"fornecedorId":%d,"processoAdministrativo":"2026/0012345","dataAbertura":"2026-11-10","infracao":"VII",
                 "sancaoProposta":"MULTA","descricaoFatos":"Atrasos reiterados na cobertura de postos.",
                 "ocorrenciaIds":[%d]%s}""";
        recusa(post(base + "/processos-sancionatorios"), processo.formatted(outro, oc1, ""), "um dos contratados");
        recusa(post(base + "/processos-sancionatorios"), processo.formatted(f, oc1,
                ",\"decisao\":\"APLICADA\",\"dataDecisao\":\"2026-12-01\",\"sancaoAplicada\":\"ADVERTENCIA\""),
                "depois de notificar");
        long ps = criar(base + "/processos-sancionatorios", operador(), processo.formatted(f, oc1,
                ",\"dataNotificacao\":\"2026-11-11\""));
        mvc.perform(get(base + "/ocorrencias").with(consulta()))
                .andExpect(jsonPath("$[?(@.id == " + oc1 + ")].situacao").value("ENCAMINHADA_SANCAO"));
        mvc.perform(get(base + "/processos-sancionatorios").with(consulta()))
                // 15 dias úteis a partir de 11/11/2026: pula 15/11 (domingo) e 20/11 (Consciência Negra)
                .andExpect(jsonPath("$[0].prazoDefesa").value("2026-12-03"))
                .andExpect(jsonPath("$[0].fase").value("AGUARDANDO_DECISAO"))
                .andExpect(jsonPath("$[0].ocorrencias", hasSize(1)));
        String decisao = ",\"dataNotificacao\":\"2026-11-11\",\"dataDefesa\":\"2026-11-25\",\"decisao\":\"APLICADA\","
                + "\"dataDecisao\":\"2026-12-10\",\"sancaoAplicada\":\"%s\",\"valorMulta\":%s,\"prazoMeses\":%s,"
                + "\"dataInicioEfeitos\":\"2026-12-15\",\"formaCobrancaMulta\":\"DESCONTO_PAGAMENTO\","
                + "\"dataIntimacaoDecisao\":\"2026-12-11\"";
        recusa(put("/api/v1/processos-sancionatorios/" + ps), processo.formatted(f, oc1,
                decisao.formatted("MULTA", "1200.00", "null")), "não prevê desconto da multa no faturamento");
        enviar(put(base + "/desconto-multa"), operador(), "{\"previsto\":true}")
                .andExpect(jsonPath("$.descontoMultaFaturamento").value(true));
        // Fora de 0,5% a 30% do valor do contrato: só aviso (o valor depende do contrato e da decisão)
        enviar(put("/api/v1/processos-sancionatorios/" + ps), operador(), processo.formatted(f, oc1,
                decisao.formatted("MULTA", "500.00", "null")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.multaForaDaFaixaLegal").value(true))
                .andExpect(jsonPath("$.pendencias[0]", containsString("fora de 0,5% a 30%")));
        recusa(put("/api/v1/processos-sancionatorios/" + ps), processo.formatted(f, oc1,
                decisao.formatted("IMPEDIMENTO", "null", "48")), "no máximo 36 meses");
        enviar(put("/api/v1/processos-sancionatorios/" + ps), operador(), processo.formatted(f, oc1,
                decisao.formatted("MULTA", "1200.00", "null")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.multaForaDaFaixaLegal").value(false))
                .andExpect(jsonPath("$.saldoMulta").value(1200.00))
                .andExpect(jsonPath("$.percentualMulta").value(1.0))
                .andExpect(jsonPath("$.situacaoMulta").value("A_RECOLHER"))
                .andExpect(jsonPath("$.fase").value("PRAZO_RECURSO"))
                .andExpect(jsonPath("$.pendencias[?(@ =~ /.*CEIS.*/)]", hasSize(1)));
        mvc.perform(delete("/api/v1/processos-sancionatorios/" + ps).with(administrador()))
                .andExpect(status().isUnprocessableContent());

        // ---- Resumo e histórico para o ateste ----
        mvc.perform(get(base + "/fiscalizacao").with(consulta()))
                .andExpect(jsonPath("$.ocorrenciasAbertas").value(1))
                .andExpect(jsonPath("$.processosEmAndamento").value(1))
                .andExpect(jsonPath("$.multasADescontar").value(1200.00))
                .andExpect(jsonPath("$.semGestorVigente").value(false));
        mvc.perform(get("/api/v1/atestes/" + at + "/historico").with(consulta()))
                .andExpect(jsonPath("$.designados[*].nome").value(org.hamcrest.Matchers.containsInAnyOrder(
                        "Bruno Gestor", "Carla Substituta", "Diego Técnico", "Eva Administrativa", "Fábio Setorial",
                        "Gabi Setorial")))
                .andExpect(jsonPath("$.ocorrencias", hasSize(4)))
                .andExpect(jsonPath("$.processos", hasSize(1)))
                .andExpect(jsonPath("$.multasADescontar").value(1200.00))
                .andExpect(jsonPath("$.ateste.valorAtestado").value(9400.00));

        // ---- Lançamento do desconto da multa no ateste da fatura seguinte (pela direção) ----
        String ateste2 = """
                {"competencia":"2026-12-01","tipoDocumento":"NOTA_FISCAL","numeroDocumento":"NF 950",
                 "valorDocumento":10000.00,"pelaDirecao":true,"dataAteste":"2026-12-16",
                 "resultados":[{"indicadorId":%d,"resultado":99},{"indicadorId":%d,"resultado":99}],
                 "descontosMulta":[{"processoId":%d,"valor":%s}]}""";
        enviar(post(base + "/atestes"), diretor(), ateste2.formatted(ind1, ind2, ps, "2000.00"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail", containsString("tem saldo de R$")));
        recusa(post(base + "/atestes"), ateste2.formatted(ind1, ind2, ps, "700.00"), "Só o gestor ou fiscal designado");
        long at2 = ((Integer) JsonPath.read(enviar(post(base + "/atestes"), diretor(),
                ateste2.formatted(ind1, ind2, ps, "700.00")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.atestadoPorDirecao").value("diretora.contratos"))
                .andExpect(jsonPath("$.valorMultasDescontadas").value(700.00))
                .andExpect(jsonPath("$.valorAPagar").value(9300.00))
                .andReturn().getResponse().getContentAsString(), "$.id")).longValue();
        enviar(post("/api/v1/atestes/" + at2 + "/atestado"), diretor(), "").andExpect(status().isOk());
        mvc.perform(get(base + "/processos-sancionatorios").with(consulta()))
                .andExpect(jsonPath("$[0].valorDescontado").value(700.00))
                .andExpect(jsonPath("$[0].saldoMulta").value(500.00))
                .andExpect(jsonPath("$[0].situacaoMulta").value("A_RECOLHER"));
        mvc.perform(get(base + "/fiscalizacao").with(consulta()))
                .andExpect(jsonPath("$.multasADescontar").value(500.00));
        // Contrato com multa cobrada por desconto não perde a previsão
        recusa(put(base + "/desconto-multa"), "{\"previsto\":false}", "Altere a forma de cobrança");

        // Servidor com registros não pode ser retirado (fica no histórico com data final)
        mvc.perform(delete("/api/v1/responsaveis/" + fiscalTec).with(administrador()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail", containsString("Informe a data final")));
        enviar(post(base + "/ocorrencias"), consulta(), ocorrencia.formatted("2026-11-03", fiscalTec))
                .andExpect(status().isForbidden());
    }
}
