package br.gov.sp.defensoria.grp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SpecVersion;
import com.networknt.schema.ValidationMessage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipInputStream;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Módulo de Obras: cadastro no padrão do TCE-SP, situações, atualização semestral e arquivos da Nova Fase IV do
 * Audesp. Os arquivos de Ajuste e Empenho são conferidos contra os schemas JSON publicados pelo TCE-SP.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ClassificacaoApiIT.Banco.class)
class ObrasApiIT {

    @Autowired
    MockMvc mvc;
    @Autowired
    org.springframework.jdbc.core.JdbcTemplate jdbc;

    private static final ObjectMapper JSON = new ObjectMapper();

    static RequestPostProcessor operador() {
        return jwt().jwt(j -> j.subject("operador.obras")).authorities(new SimpleGrantedAuthority("ROLE_OPERADOR"));
    }

    static RequestPostProcessor gestor() {
        return jwt().jwt(j -> j.subject("gestor.obras")).authorities(new SimpleGrantedAuthority("ROLE_GESTOR"));
    }

    static RequestPostProcessor administrador() {
        return jwt().jwt(j -> j.subject("admin.obras")).authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR"));
    }

    static RequestPostProcessor consulta() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_CONSULTA"));
    }

    private long id(String json) {
        return ((Integer) JsonPath.read(json, "$.id")).longValue();
    }

    private long criar(String url, RequestPostProcessor quem, String corpo) throws Exception {
        return id(mvc.perform(post(url).with(quem).contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }

    private long criarMedicao(String base, String corpo) throws Exception {
        String r = mvc.perform(post(base + "/medicoes").with(operador()).contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.<Number>read(r, "$.medicao.id").longValue();
    }

    private long buscar(String url, String tipo, String campo, String valor) throws Exception {
        String json = mvc.perform(get(url).param("tipo", tipo).with(consulta())).andReturn().getResponse().getContentAsString();
        List<Integer> ids = JsonPath.read(json, "$[?(@." + campo + " == '" + valor + "')].id");
        return ids.getFirst();
    }

    private long idUg(String codigo) throws Exception {
        String json = mvc.perform(get("/api/v1/unidades-gestoras").with(consulta())).andReturn().getResponse().getContentAsString();
        List<Integer> ids = JsonPath.read(json, "$[?(@.codigo == '" + codigo + "')].id");
        return ids.getFirst();
    }

    private static Set<ValidationMessage> validar(String schema, byte[] arquivo) throws Exception {
        try (InputStream in = ObrasApiIT.class.getResourceAsStream("/audesp/" + schema)) {
            JsonSchema s = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V7).getSchema(in);
            return s.validate(JSON.readTree(arquivo));
        }
    }

    private byte[] baixar(String url, String... params) throws Exception {
        var req = get(url).with(consulta());
        for (int i = 0; i < params.length; i += 2) {
            req = req.param(params[i], params[i + 1]);
        }
        return mvc.perform(req).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
    }

    private String obraJson(long contrato, String extra) {
        return """
                {"contratoId":%d,"nome":"Reforma da sede de Santos","categoria":7,"tipoObraServico":105,
                 "regimeExecucao":2,"areaAtuacao":12,"codigoContratoAudesp":"0123456789012320000152026",
                 "codigoEditalAudesp":"012345678901231000102026","itensLicitacao":"1, 2,3",
                 "fonteRecursoAudesp":1,"dataInicioObra":"2026-04-01","prazoExecucaoDias":180,
                 "enderecos":[{"municipioAudesp":%d,"municipioNome":"Santos","descricao":"Rua Exemplo, 100 - Centro",
                               "latitude":-23.9608,"longitude":-46.3336}]%s}
                """.formatted(contrato, 7107, extra);
    }

    @Test
    void cadastroSituacoesSemestralEArquivosDoAudesp() throws Exception {
        int ano = 2037;
        long ug = idUg("420101");

        // Códigos do Audesp da UG (Tabelas > Unidades Gestoras)
        mvc.perform(put("/api/v1/tabelas/unidades-gestoras/" + ug).with(administrador())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Defensoria Pública Geral","sigla":"DPG","ativa":true,"usaReceita":true,
                                 "usaOrcamento":true,"usaContratos":true,"audespMunicipio":7107,"audespEntidade":10048}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.audespMunicipio").value(7107))
                .andExpect(jsonPath("$.audespEntidade").value(10048));

        // LOA e dotação para o empenho
        long fonte = buscar("/api/v1/fontes-recurso", "", "codigo", "001.001.001");
        mvc.perform(post("/api/v1/loas").with(gestor()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"exercicio\":%d}".formatted(ano))).andExpect(status().isCreated());
        long programa = criar("/api/v1/classificacoes-despesa", administrador(), "{\"tipo\":\"PROGRAMA\",\"codigo\":\"4850\",\"descricao\":\"Programa O\"}");
        long acao = criar("/api/v1/classificacoes-despesa", administrador(), "{\"tipo\":\"ACAO\",\"codigo\":\"5850\",\"descricao\":\"Ação O\"}");
        long obrasEInstalacoes = buscar("/api/v1/classificacoes-despesa", "NATUREZA", "codigo", "4.4.90.51");
        long dotacao = criar("/api/v1/loas/" + ano + "/dotacoes", gestor(), """
                {"unidadeGestoraId":%d,"funcaoId":%d,"subfuncaoId":%d,"programaId":%d,"acaoId":%d,
                 "naturezaId":%d,"fonteId":%d,"valor":900000}
                """.formatted(ug, buscar("/api/v1/classificacoes-despesa", "FUNCAO", "codigo", "04"),
                buscar("/api/v1/classificacoes-despesa", "SUBFUNCAO", "codigo", "122"), programa, acao,
                obrasEInstalacoes, fonte));

        long f = criar("/api/v1/fornecedores", operador(),
                "{\"tipoPessoa\":\"JURIDICA\",\"documento\":\"33.444.555/0001-81\",\"nome\":\"Construtora Litoral Ltda\"}");
        long modalidade = buscar("/api/v1/apoio-contratos", "MODALIDADE", "descricao", "Pregão Eletrônico");
        long contrato = criar("/api/v1/contratos", operador(), """
                {"unidadeGestoraId":%d,"numero":3501,"ano":2026,"processoAdministrativo":"2026/0003501","situacao":"EM_EXECUCAO",
                 "objeto":"Reforma da sede da Defensoria em Santos","formaContratacao":"LICITACAO","modalidadeId":%d,
                 "naturezaDespesaId":%d,"valorOriginal":850000,"dataAssinatura":"2026-03-10",
                 "dataInicioVigencia":"2026-03-10","prazoVigencia":12,"unidadePrazo":"MESES","fornecedorIds":[%d]}
                """.formatted(ug, modalidade, obrasEInstalacoes, f));
        long empenho = criar("/api/v1/contratos/" + contrato + "/empenhos", operador(), """
                {"unidadeGestoraId":%d,"ano":%d,"numero":"%dNE00123","dataEmissao":"%d-01-10","dotacaoId":%d,
                 "fornecedorId":%d,"meses":{"1":100000}}
                """.formatted(ug, ano, ano, ano, dotacao, f));

        // O contrato aparece para escolher; depois de virar obra, não aparece mais
        mvc.perform(get("/api/v1/obras/contratos-disponiveis").param("texto", "Santos").with(consulta()))
                .andExpect(jsonPath("$[?(@.id == %d)]".formatted(contrato)).exists());

        // Validações do cadastro
        mvc.perform(post("/api/v1/obras").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content(obraJson(contrato, "").replace("\"tipoObraServico\":105", "\"tipoObraServico\":212")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Para uma obra, escolha um tipo que começa com \"Obras\"."));
        mvc.perform(post("/api/v1/obras").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content(obraJson(contrato, ",\"licencaAmbiental\":true")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Se existe licença ambiental, cadastre ao menos uma (tipo, número e data)."));

        long obra = criar("/api/v1/obras", operador(), obraJson(contrato, """
                ,"licencaAmbiental":true,"licencas":[{"tipo":"Licença de Instalação","numero":"LI-123","dataEmissao":"2026-02-01"}]"""));
        mvc.perform(get("/api/v1/obras/" + obra).with(consulta()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itensLicitacao").value("1,2,3"))
                .andExpect(jsonPath("$.contrato.numeroAno").value("3501/2026"))
                .andExpect(jsonPath("$.contrato.ugComCodigosAudesp").value(true))
                .andExpect(jsonPath("$.dataPrevistaTermino").value("2026-09-27"))
                .andExpect(jsonPath("$.grupo").value("SEM_SITUACAO"))
                .andExpect(jsonPath("$.enderecos[0].latitude").value(-23.9608));
        mvc.perform(post("/api/v1/obras").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content(obraJson(contrato, "")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Este contrato já tem uma obra cadastrada."));
        mvc.perform(get("/api/v1/obras/contratos-disponiveis").param("texto", "Santos").with(consulta()))
                .andExpect(jsonPath("$[?(@.id == %d)]".formatted(contrato)).doesNotExist());

        // Situações
        mvc.perform(post("/api/v1/obras/" + obra + "/situacoes").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codigo\":39,\"dataSituacao\":\"2026-08-01\"}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Informe a data em que a obra foi paralisada."));
        mvc.perform(post("/api/v1/obras/" + obra + "/situacoes").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codigo\":49,\"dataSituacao\":\"2026-08-01\",\"dataParalisacao\":\"2026-07-20\"}"))
                .andExpect(jsonPath("$.detail").value("Na situação \"Paralisada - outros motivos\", descreva o motivo."));
        criar("/api/v1/obras/" + obra + "/situacoes", operador(), "{\"codigo\":10,\"dataSituacao\":\"2026-04-01\"}");
        long paralisada = criar("/api/v1/obras/" + obra + "/situacoes", operador(),
                "{\"codigo\":39,\"dataSituacao\":\"2026-08-01\",\"dataParalisacao\":\"2026-07-20\"}");
        mvc.perform(get("/api/v1/obras").param("situacao", "PARALISADA").with(consulta()))
                .andExpect(jsonPath("$[?(@.id == %d)].situacaoAtual.codigo".formatted(obra)).value(39));

        // Conferência: tudo pronto para gerar
        mvc.perform(get("/api/v1/obras/" + obra + "/audesp").with(consulta()))
                .andExpect(jsonPath("$[0].documento").value("AJUSTE"))
                .andExpect(jsonPath("$[0].pendencias.length()").value(0))
                .andExpect(jsonPath("$[?(@.documento == 'ATUALIZACAO_SEMESTRAL' && @.referencia == '2026-06')]").exists())
                .andExpect(jsonPath("$[?(@.documento == 'EMPENHO' && @.referencia == '%d')]".formatted(empenho)).exists());

        // Ajuste: confere com o schema oficial do TCE-SP
        byte[] ajuste = baixar("/api/v1/obras/" + obra + "/audesp/arquivo", "documento", "AJUSTE");
        assertThat(validar("ajuste_schema.json", ajuste)).isEmpty();
        JsonNode a = JSON.readTree(ajuste);
        assertThat(a.at("/descritor/municipio").asInt()).isEqualTo(7107);
        assertThat(a.at("/descritor/retificacao").asBoolean()).isFalse();
        assertThat(a.at("/categoriaProcessoId").asInt()).isEqualTo(7);
        assertThat(a.at("/tipoObjetoContrato").asInt()).isEqualTo(19);
        assertThat(a.at("/despesas/0").asText()).isEqualTo("44905100");
        assertThat(a.at("/itens").toString()).isEqualTo("[1,2,3]");
        assertThat(a.at("/niFornecedor").asText()).isEqualTo("33444555000181");
        assertThat(a.at("/valorInicial").decimalValue()).isEqualByComparingTo("850000");
        assertThat(new String(ajuste, StandardCharsets.UTF_8)).contains("\"valorInicial\" : 850000.0000");

        // Empenho: número do SIAFEM vira só os dígitos finais, sem zero à esquerda; confere com o schema oficial
        byte[] emp = baixar("/api/v1/obras/" + obra + "/audesp/arquivo", "documento", "EMPENHO", "referencia",
                String.valueOf(empenho));
        assertThat(validar("empenho_schema.json", emp)).isEmpty();
        JsonNode e = JSON.readTree(emp);
        assertThat(e.at("/descritor/numeroEmpenho").asText()).isEqualTo("123");
        assertThat(e.at("/codigoNaturezaDespesa").asText()).isEqualTo("44905100");

        // Dados adicionais (planilha 2026_v05)
        JsonNode d = JSON.readTree(baixar("/api/v1/obras/" + obra + "/audesp/arquivo", "documento", "DADOS_ADICIONAIS"));
        assertThat(d.at("/tipoObraServicoEngenharia").asInt()).isEqualTo(105);
        assertThat(d.at("/existeLicencaAmbiental").asInt()).isEqualTo(1);
        assertThat(d.at("/enderecoObra/0/latitudeObra").decimalValue()).isEqualByComparingTo("-23.9608");

        // Atualização semestral: 1º semestre em execução; 2º semestre paralisada
        JsonNode s1 = JSON.readTree(baixar("/api/v1/obras/" + obra + "/audesp/arquivo", "documento",
                "ATUALIZACAO_SEMESTRAL", "referencia", "2026-06"));
        assertThat(s1.at("/situacaoObra").asInt()).isEqualTo(10);
        assertThat(s1.at("/dataSituacaoObra").asText()).isEqualTo("2026-04-01");
        JsonNode s2 = JSON.readTree(baixar("/api/v1/obras/" + obra + "/audesp/arquivo", "documento",
                "ATUALIZACAO_SEMESTRAL", "referencia", "2026-12"));
        assertThat(s2.at("/situacaoObra").asInt()).isEqualTo(39);
        assertThat(s2.at("/dataParalisacao").asText()).isEqualTo("2026-07-20");
        assertThat(s2.at("/descritor/mesReferencia").asInt()).isEqualTo(12);

        mvc.perform(get("/api/v1/obras/atualizacao-semestral").param("ano", "2026").param("mes", "12").with(consulta()))
                .andExpect(jsonPath("$[?(@.obra.id == %d)].situacao.codigo".formatted(obra)).value(39))
                .andExpect(jsonPath("$[?(@.obra.id == %d)].dataSituacao".formatted(obra)).value("2026-08-01"));
        byte[] zip = mvc.perform(get("/api/v1/obras/atualizacao-semestral/arquivo").param("ano", "2026").param("mes", "12")
                        .with(consulta()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/zip"))
                .andReturn().getResponse().getContentAsByteArray();
        List<String> nomes = new ArrayList<>();
        try (ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(zip))) {
            for (var entrada = z.getNextEntry(); entrada != null; entrada = z.getNextEntry()) {
                nomes.add(entrada.getName());
            }
        }
        assertThat(nomes).contains("audesp-atualizacao-semestral-contrato-3501-2026-2026-12.json");

        // Registrar o envio; gerar de novo vira retificação
        mvc.perform(post("/api/v1/obras/atualizacao-semestral/envios").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ano\":2026,\"mes\":12,\"obraIds\":[%d],\"dataEnvio\":\"2026-12-15\"}".formatted(obra)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].retificacao").value(false));
        long envioAjuste = criar("/api/v1/obras/" + obra + "/envios", operador(),
                "{\"documento\":\"AJUSTE\",\"protocolo\":\"F4AJU71071004816734\",\"dataEnvio\":\"2026-12-01\"}");
        JsonNode retificado = JSON.readTree(baixar("/api/v1/obras/" + obra + "/audesp/arquivo", "documento", "AJUSTE"));
        assertThat(retificado.at("/descritor/retificacao").asBoolean()).isTrue();
        mvc.perform(get("/api/v1/obras/" + obra + "/audesp").with(consulta()))
                .andExpect(jsonPath("$[0].ultimoEnvio.protocolo").value("F4AJU71071004816734"));
        mvc.perform(get("/api/v1/obras/atualizacao-semestral").param("ano", "2026").param("mes", "12").with(consulta()))
                .andExpect(jsonPath("$[?(@.obra.id == %d)].envio.dataEnvio".formatted(obra)).value("2026-12-15"));

        // Obra encerrada: não aceita situação depois do encerramento
        criar("/api/v1/obras/" + obra + "/situacoes", operador(), "{\"codigo\":90,\"dataSituacao\":\"2026-12-01\"}");
        mvc.perform(post("/api/v1/obras/" + obra + "/situacoes").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"codigo\":10,\"dataSituacao\":\"2026-12-02\"}"))
                .andExpect(jsonPath("$.detail").value("A obra já está encerrada. Para corrigir, exclua a situação de encerramento."));

        // Exclusões: só Gestor/Administrador; obra com envio não pode ser excluída
        mvc.perform(delete("/api/v1/obras/" + obra + "/situacoes/" + paralisada).with(operador())).andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/obras/" + obra + "/situacoes/" + paralisada).with(gestor())).andExpect(status().isNoContent());
        mvc.perform(delete("/api/v1/obras/" + obra).with(gestor()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("A obra já tem arquivos enviados ao TCE-SP e não pode ser excluída."));
        mvc.perform(delete("/api/v1/obras/" + obra + "/envios/" + envioAjuste).with(gestor())).andExpect(status().isNoContent());
    }

    @Test
    void pendenciasImpedemGerarOArquivo() throws Exception {
        long ug = idUg("420030");
        long f = criar("/api/v1/fornecedores", operador(),
                "{\"tipoPessoa\":\"JURIDICA\",\"documento\":\"44.555.666/0001-81\",\"nome\":\"Climatiza Ltda\"}");
        long contrato = criar("/api/v1/contratos", operador(), """
                {"unidadeGestoraId":%d,"numero":3502,"ano":2026,"processoAdministrativo":"2026/0003502","situacao":"EM_EXECUCAO",
                 "objeto":"Manutenção do ar condicionado","formaContratacao":"DISPENSA","valorOriginal":90000,
                 "dataInicioVigencia":"2026-05-01","prazoVigencia":12,"unidadePrazo":"MESES","fornecedorIds":[%d]}
                """.formatted(ug, f));
        long obra = criar("/api/v1/obras", operador(), """
                {"contratoId":%d,"nome":"Ar condicionado da EDEPE","categoria":9,"tipoObraServico":212,"regimeExecucao":1,
                 "enderecos":[{"municipioAudesp":1,"descricao":"Rua Boa Vista, 200","latitude":-23.54,"longitude":-46.63}]}
                """.formatted(contrato));
        mvc.perform(get("/api/v1/obras/" + obra + "/audesp").with(consulta()))
                .andExpect(jsonPath("$[0].pendencias[0]").value(
                        "Cadastre os códigos do Audesp (município e entidade) da UG 420030 em Tabelas > Unidades Gestoras."))
                .andExpect(jsonPath("$[0].pendencias[?(@ =~ /.*data de assinatura.*/)]").exists());
        mvc.perform(get("/api/v1/obras/" + obra + "/audesp/arquivo").param("documento", "AJUSTE").with(consulta()))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(get("/api/v1/obras/dominios").with(consulta()))
                .andExpect(jsonPath("$.situacaoObra.length()").value(21))
                .andExpect(jsonPath("$.tipoObraServico[?(@.codigo == 212)].descricao")
                        .value("Serviços de engenharia: sistemas de climatização e ar condicionado"));
    }

    /** Planilha da contratada: cabeçalho numa linha abaixo do título, colunas em outra ordem, números em texto. */
    private static byte[] planilhaContratada(String dataBaseSegundaLinha) throws Exception {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet aba = wb.createSheet("Orçamento");
            aba.createRow(0).createCell(0).setCellValue("ORÇAMENTO CONTRATADO - REFORMA");
            String[] cab = {"Fonte", "Data-base", "Etapa", "Sub-etapa", "Código do item", "Descrição",
                    "Unidade de medida", "Quantidade", "Custo unitário", "Custo total", "BDI (%)", "Preço unitário",
                    "Preço total"};
            Row c = aba.createRow(2);
            for (int i = 0; i < cab.length; i++) {
                c.createCell(i).setCellValue(cab[i]);
            }
            Row r1 = aba.createRow(3);
            Object[] l1 = {"CPOS", "2026/03", "1 - Serviços preliminares", "1.1 - Remoções e demolições", "03.01.020",
                    "Demolição manual de alvenaria", "m3", 100.0, 1000.0, 100000.0, 25.0, 1250.0, 125000.0};
            Row r2 = aba.createRow(4);
            Object[] l2 = {"SINAPI", dataBaseSegundaLinha, "2 - Estrutura", "2.1 - Concreto", "94965",
                    "Concreto fck 25 MPa", "m3", "1.000,00", "1.500,00", "1.500.000,00", "25", "1.875,00",
                    "1.875.000,00"};
            for (int i = 0; i < l1.length; i++) {
                if (l1[i] instanceof Double d) r1.createCell(i).setCellValue(d); else r1.createCell(i).setCellValue((String) l1[i]);
                r2.createCell(i).setCellValue((String) (l2[i] instanceof String t ? t : String.valueOf(l2[i])));
            }
            wb.write(out);
            return out.toByteArray();
        }
    }

    @Test
    void faroETermoAditivo() throws Exception {
        long ug = idUg("420031");
        String ugJson = mvc.perform(get("/api/v1/tabelas/unidades-gestoras").with(administrador()))
                .andReturn().getResponse().getContentAsString();
        String nomeUg = JsonPath.<List<String>>read(ugJson, "$[?(@.id == %d)].nome".formatted(ug)).getFirst();
        String siglaUg = JsonPath.<List<String>>read(ugJson, "$[?(@.id == %d)].sigla".formatted(ug)).getFirst();
        String cnpjUg = JsonPath.<List<String>>read(ugJson, "$[?(@.id == %d)].cnpj".formatted(ug)).getFirst();
        mvc.perform(put("/api/v1/tabelas/unidades-gestoras/" + ug).with(administrador()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"%s","sigla":"%s","cnpj":%s,"ativa":true,"usaReceita":true,"usaOrcamento":true,"usaContratos":true,
                                 "audespMunicipio":7107,"audespEntidade":10049}
                                """.formatted(nomeUg, siglaUg, cnpjUg == null ? "null" : "\"" + cnpjUg + "\"")))
                .andExpect(status().isOk());
        long natureza = buscar("/api/v1/classificacoes-despesa", "NATUREZA", "codigo", "4.4.90.51");
        long modalidade = buscar("/api/v1/apoio-contratos", "MODALIDADE", "descricao", "Pregão Eletrônico");
        long f = criar("/api/v1/fornecedores", operador(),
                "{\"tipoPessoa\":\"JURIDICA\",\"documento\":\"55.666.777/0001-81\",\"nome\":\"Construtora Grande Ltda\"}");
        long contrato = criar("/api/v1/contratos", operador(), """
                {"unidadeGestoraId":%d,"numero":3503,"ano":2026,"processoAdministrativo":"2026/0003503","situacao":"EM_EXECUCAO",
                 "objeto":"Construção da nova sede regional","formaContratacao":"LICITACAO","modalidadeId":%d,
                 "naturezaDespesaId":%d,"valorOriginal":2000000,"dataAssinatura":"2026-03-10",
                 "dataInicioVigencia":"2026-03-10","prazoVigencia":12,"unidadePrazo":"MESES","fornecedorIds":[%d]}
                """.formatted(ug, modalidade, natureza, f));
        long tipo = buscar("/api/v1/apoio-contratos", "TIPO_ADITIVO", "descricao",
                "Acréscimo de valor por aumento de quantitativo");
        long aditivo = criar("/api/v1/contratos/" + contrato + "/aditivos", operador(), """
                {"especie":"ADITIVO","nome":"1º Termo Aditivo","tipoAditivoId":%d,"valor":500000,
                 "dataAssinatura":"2026-11-10","dataInicioVigencia":"2027-03-10","prazoVigencia":6,"unidadePrazo":"MESES",
                 "observacao":"Inclui fundação especial"}
                """.formatted(tipo));
        long obra = criar("/api/v1/obras", operador(), """
                {"contratoId":%d,"nome":"Nova sede regional","categoria":7,"tipoObraServico":101,"regimeExecucao":2,
                 "codigoContratoAudesp":"0123456789012320000182026","codigoEditalAudesp":"012345678901231000182026",
                 "itensLicitacao":"1",
                 "enderecos":[{"municipioAudesp":7107,"descricao":"Av. Paulista, 1","latitude":-23.56,"longitude":-46.65}]}
                """.formatted(contrato));

        // Contrato de R$ 2,5 mi (com o aditivo): FARO obrigatório; falta a planilha e o envio do Ajuste
        mvc.perform(get("/api/v1/obras/" + obra + "/audesp").with(consulta()))
                .andExpect(jsonPath("$[?(@.documento == 'FARO')].pendencias[0]")
                        .value("Importe a planilha orçamentária contratada (aba Planilha orçamentária)."))
                .andExpect(jsonPath("$[?(@.documento == 'TERMO_ADITIVO')].pendencias[0]")
                        .value("Informe o código do termo aditivo no Audesp/PNCP (botão Dados do termo)."));

        // Planilha fora do leiaute: erro com a linha
        mvc.perform(multipart("/api/v1/obras/" + obra + "/planilha")
                        .file(new MockMultipartFile("arquivo", "orcamento.xlsx", "application/octet-stream",
                                planilhaContratada("março/26")))
                        .with(operador()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("Linha 5: Data-base")));

        // Importa: data-base 03/2026 vira 2026/03; números em texto com milhar
        mvc.perform(multipart("/api/v1/obras/" + obra + "/planilha")
                        .file(new MockMultipartFile("arquivo", "orcamento.xlsx", "application/octet-stream",
                                planilhaContratada("03/2026")))
                        .with(operador()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itens.length()").value(2))
                .andExpect(jsonPath("$.itens[1].dataBase").value("2026/03"))
                .andExpect(jsonPath("$.itens[1].precoTotal").value(1875000.00))
                .andExpect(jsonPath("$.precoTotal").value(2000000.00))
                .andExpect(jsonPath("$.custoTotal").value(1600000.00))
                .andExpect(jsonPath("$.exigeFaro").value(true))
                .andExpect(jsonPath("$.arquivo").value("orcamento.xlsx"))
                .andExpect(jsonPath("$.avisos.length()").value(0));

        // Sem o envio do Ajuste, o FARO não pode ser gerado
        mvc.perform(get("/api/v1/obras/" + obra + "/audesp/arquivo").param("documento", "FARO").with(consulta()))
                .andExpect(status().isUnprocessableContent());
        criar("/api/v1/obras/" + obra + "/envios", operador(),
                "{\"documento\":\"AJUSTE\",\"dataEnvio\":\"2026-12-01\"}");
        mvc.perform(get("/api/v1/obras/" + obra + "/audesp").with(consulta()))
                .andExpect(jsonPath("$[?(@.documento == 'FARO')].pendencias.length()").value(0))
                .andExpect(jsonPath("$[?(@.documento == 'FARO')].avisos[0]").value(
                        "Prazo do FARO: até 11/12/2026 (10 dias corridos depois do envio do Ajuste em 01/12/2026)."));

        // Planilha gerada para o FARO: 13 colunas na ordem do leiaute
        byte[] xlsx = mvc.perform(get("/api/v1/obras/" + obra + "/audesp/arquivo").param("documento", "FARO").with(consulta()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type",
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .andReturn().getResponse().getContentAsByteArray();
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(xlsx))) {
            Sheet aba = wb.getSheetAt(0);
            assertThat(aba.getRow(0).getCell(0).getStringCellValue()).isEqualTo("Fonte");
            assertThat(aba.getRow(0).getCell(12).getStringCellValue()).isEqualTo("Preço total");
            assertThat(aba.getRow(2).getCell(1).getStringCellValue()).isEqualTo("2026/03");
            assertThat(aba.getRow(2).getCell(12).getNumericCellValue()).isEqualTo(1875000.0);
        }
        long envioFaro = criar("/api/v1/obras/" + obra + "/envios", operador(),
                "{\"documento\":\"FARO\",\"protocolo\":\"FARO-1\",\"dataEnvio\":\"2026-12-05\"}");
        byte[] enviado = mvc.perform(get("/api/v1/obras/" + obra + "/envios/" + envioFaro + "/arquivo").with(consulta()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(enviado))) {
            assertThat(wb.getSheetAt(0).getLastRowNum()).isEqualTo(2);
        }
        mvc.perform(get("/api/v1/obras/planilha-modelo").with(consulta())).andExpect(status().isOk());

        // Termo aditivo: dados do Audesp e arquivo
        mvc.perform(put("/api/v1/obras/" + obra + "/termos/" + aditivo).with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"codigoTermoAudesp":"012345678901232000018202601","fundamentoLegal":"Lei 14.133/2021, art. 124"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sequencia").value(1))
                .andExpect(jsonPath("$.codigoTermoAudesp").value("012345678901232000018202601"));
        JsonNode t = JSON.readTree(baixar("/api/v1/obras/" + obra + "/audesp/arquivo", "documento", "TERMO_ADITIVO",
                "referencia", String.valueOf(aditivo)));
        assertThat(t.at("/descritor/codigoTermoContrato").asText()).isEqualTo("012345678901232000018202601");
        assertThat(t.at("/descritor/entidade").asInt()).isEqualTo(10049);
        assertThat(t.at("/tipoTermoContratoId").asInt()).isEqualTo(2);
        assertThat(t.at("/numeroTermoContrato").asText()).isEqualTo("1");
        assertThat(t.at("/qualificacaoAcrescimoSupressao").asBoolean()).isTrue();
        assertThat(t.at("/qualificacaoVigencia").asBoolean()).isTrue();
        assertThat(t.at("/qualificacaoInformativo").asBoolean()).isTrue();
        assertThat(t.at("/valorAcrescido").decimalValue()).isEqualByComparingTo("500000");
        assertThat(t.at("/valorGlobal").decimalValue()).isEqualByComparingTo("2500000");
        assertThat(t.at("/prazoAditadoDias").asInt()).isEqualTo(184);
        assertThat(t.at("/dataVigenciaFim").asText()).isEqualTo("2027-09-09");
        assertThat(t.at("/fundamentoLegal").asText()).isEqualTo("Lei 14.133/2021, art. 124");

        // Excluir a planilha: só Gestor/Administrador
        mvc.perform(delete("/api/v1/obras/" + obra + "/planilha").with(operador())).andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/obras/" + obra + "/planilha").with(gestor())).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/obras/" + obra + "/planilha").with(consulta()))
                .andExpect(jsonPath("$.itens.length()").value(0))
                .andExpect(jsonPath("$.arquivo").doesNotExist());
    }

    @Test
    void cronogramaMedicoesEDiario() throws Exception {
        long ug = idUg("420101");
        long natureza = buscar("/api/v1/classificacoes-despesa", "NATUREZA", "codigo", "4.4.90.51");
        long modalidade = buscar("/api/v1/apoio-contratos", "MODALIDADE", "descricao", "Pregão Eletrônico");
        long f = criar("/api/v1/fornecedores", operador(),
                "{\"tipoPessoa\":\"JURIDICA\",\"documento\":\"77.889.900/0001-66\",\"nome\":\"Construtora Medida Ltda\"}");
        long contrato = criar("/api/v1/contratos", operador(), """
                {"unidadeGestoraId":%d,"numero":3504,"ano":2026,"processoAdministrativo":"2026/0003504","situacao":"EM_EXECUCAO",
                 "objeto":"Ampliação do prédio","formaContratacao":"LICITACAO","modalidadeId":%d,
                 "naturezaDespesaId":%d,"valorOriginal":2000000,"dataAssinatura":"2026-09-10",
                 "dataInicioVigencia":"2026-09-10","prazoVigencia":12,"unidadePrazo":"MESES","fornecedorIds":[%d]}
                """.formatted(ug, modalidade, natureza, f));
        long obra = criar("/api/v1/obras", operador(), """
                {"contratoId":%d,"nome":"Ampliação do prédio","categoria":7,"tipoObraServico":101,"regimeExecucao":2,
                 "enderecos":[{"municipioAudesp":7107,"descricao":"Rua A, 1","latitude":-23.56,"longitude":-46.65}]}
                """.formatted(contrato));
        String base = "/api/v1/obras/" + obra;

        // Sem planilha: nem cronograma nem medição
        mvc.perform(put(base + "/cronograma").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"parcelas\":[]}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Importe a planilha orçamentária antes de montar o cronograma."));
        mvc.perform(post(base + "/medicoes").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"periodoInicio\":\"2026-10-01\",\"periodoFim\":\"2026-10-31\",\"itens\":[]}"))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(multipart(base + "/planilha")
                        .file(new MockMultipartFile("arquivo", "orcamento.xlsx", "application/octet-stream",
                                planilhaContratada("03/2026")))
                        .with(operador()))
                .andExpect(status().isOk());

        // Cronograma: etapa 2 prevista com R$ 50 mil a menos que a planilha (aviso)
        mvc.perform(put(base + "/cronograma").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"parcelas":[
                                  {"etapa":"1 - Serviços preliminares","mes":"2026-10","valor":125000},
                                  {"etapa":"2 - Estrutura","mes":"2026-10","valor":375000},
                                  {"etapa":"2 - Estrutura","mes":"2026-11","valor":750000},
                                  {"etapa":"2 - Estrutura","mes":"2026-12","valor":700000},
                                  {"etapa":"2 - Estrutura","mes":"2027-01","valor":0}]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valorTotal").value(2000000.00))
                .andExpect(jsonPath("$.parcelas.length()").value(4))
                .andExpect(jsonPath("$.meses.length()").value(3))
                .andExpect(jsonPath("$.meses[0].mes").value("2026-10"))
                .andExpect(jsonPath("$.meses[2].previstoAcumulado").value(1950000.00))
                .andExpect(jsonPath("$.meses[2].percentualPrevistoAcumulado").value(97.50))
                .andExpect(jsonPath("$.avisos.length()").value(1))
                .andExpect(jsonPath("$.avisos[0]").value(org.hamcrest.Matchers.startsWith("Etapa 2 - Estrutura: o cronograma prevê")));
        mvc.perform(put(base + "/cronograma").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"parcelas\":[{\"etapa\":\"9 - Inexistente\",\"mes\":\"2026-10\",\"valor\":1}]}"))
                .andExpect(status().isUnprocessableContent());

        // Outra pessoa abriu o cronograma antes desta gravação: é avisada, e nada muda
        String aberta = JsonPath.read(mvc.perform(get(base + "/cronograma").with(consulta()))
                .andReturn().getResponse().getContentAsString(), "$.versao");
        mvc.perform(put(base + "/cronograma").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .header("X-GRP-Versao", "Cronograma:" + obra + ":0:0").content("{\"parcelas\":[]}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.versaoAtual").value(aberta));
        mvc.perform(get(base + "/cronograma").with(consulta())).andExpect(jsonPath("$.versao").value(aberta));

        // Itens para a medição nova
        String nova = mvc.perform(get(base + "/medicoes/nova").with(consulta()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[1].saldo").value(1000.00))
                .andReturn().getResponse().getContentAsString();
        long demolicao = JsonPath.<Number>read(nova, "$[0].itemId").longValue();
        long concreto = JsonPath.<Number>read(nova, "$[1].itemId").longValue();

        long m1 = criarMedicao(base, """
                {"periodoInicio":"2026-10-01","periodoFim":"2026-10-31","observacao":"Primeira medição",
                 "itens":[{"itemId":%d,"quantidade":100},{"itemId":%d,"quantidade":200}]}
                """.formatted(demolicao, concreto));
        mvc.perform(get(base + "/medicoes").with(consulta()))
                .andExpect(jsonPath("$[0].numero").value(1))
                .andExpect(jsonPath("$[0].situacao").value("RASCUNHO"))
                .andExpect(jsonPath("$[0].valor").value(500000.00));
        // período sobreposto e acumulado acima do contratado
        mvc.perform(post(base + "/medicoes").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"periodoInicio":"2026-10-15","periodoFim":"2026-11-30","itens":[{"itemId":%d,"quantidade":1}]}
                                """.formatted(concreto)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("sobrepõe ao da medição 1")));
        mvc.perform(post(base + "/medicoes").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"periodoInicio":"2026-11-01","periodoFim":"2026-11-30","itens":[{"itemId":%d,"quantidade":1}]}
                                """.formatted(demolicao)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("passa da quantidade contratada")));
        long m2 = criarMedicao(base, """
                {"periodoInicio":"2026-11-01","periodoFim":"2026-11-30","itens":[{"itemId":%d,"quantidade":300.5}]}
                """.formatted(concreto));
        mvc.perform(put(base + "/medicoes/" + m2).with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"periodoInicio":"2026-11-01","periodoFim":"2026-11-30","itens":[{"itemId":%d,"quantidade":300}]}
                                """.formatted(concreto)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.medicao.valor").value(562500.00));

        // Com medições, a planilha fica travada
        mvc.perform(multipart(base + "/planilha")
                        .file(new MockMultipartFile("arquivo", "orcamento.xlsx", "application/octet-stream",
                                planilhaContratada("03/2026")))
                        .with(operador()))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(delete(base + "/planilha").with(gestor())).andExpect(status().isUnprocessableContent());

        // Aprovar: Gestor/Administrador; aprovada fica travada e entra no realizado
        mvc.perform(post(base + "/medicoes/" + m1 + "/aprovacao").with(operador())).andExpect(status().isForbidden());
        mvc.perform(post(base + "/medicoes/" + m1 + "/aprovacao").with(gestor()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.medicao.situacao").value("APROVADA"));
        mvc.perform(put(base + "/medicoes/" + m1).with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"periodoInicio\":\"2026-10-01\",\"periodoFim\":\"2026-10-31\",\"itens\":[]}"))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(get(base + "/cronograma").with(consulta()))
                .andExpect(jsonPath("$.meses[0].realizado").value(500000.00))
                .andExpect(jsonPath("$.meses[1].realizado").value(0))
                .andExpect(jsonPath("$.meses[2].percentualRealizadoAcumulado").value(25.00))
                .andExpect(jsonPath("$.etapas[0].percentualRealizado").value(100.00))
                .andExpect(jsonPath("$.etapas[1].realizado").value(375000.00));
        mvc.perform(get(base + "/medicoes/" + m2).with(consulta()))
                .andExpect(jsonPath("$.linhas[1].anterior").value(200.00))
                .andExpect(jsonPath("$.linhas[1].nesta").value(300.00))
                .andExpect(jsonPath("$.linhas[1].saldo").value(500.00))
                .andExpect(jsonPath("$.medicao.valorAcumulado").value(1062500.00))
                .andExpect(jsonPath("$.medicao.percentualAcumulado").value(53.13));
        byte[] boletim = mvc.perform(get(base + "/medicoes/" + m2 + "/boletim").with(consulta()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(boletim))) {
            assertThat(wb.getSheetAt(0).getRow(0).getCell(0).getStringCellValue()).isEqualTo("Boletim de medição nº 2");
        }

        // Excluir: só rascunho e só a última; reabrir só o Administrador
        mvc.perform(delete(base + "/medicoes/" + m1).with(gestor())).andExpect(status().isUnprocessableContent());
        mvc.perform(post(base + "/medicoes/" + m1 + "/reabertura").with(gestor())).andExpect(status().isForbidden());
        mvc.perform(post(base + "/medicoes/" + m1 + "/reabertura").with(administrador()))
                .andExpect(jsonPath("$.medicao.situacao").value("RASCUNHO"));
        mvc.perform(delete(base + "/medicoes/" + m1).with(gestor()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.startsWith("Só a última medição")));
        mvc.perform(delete(base + "/medicoes/" + m2).with(operador())).andExpect(status().isForbidden());
        mvc.perform(delete(base + "/medicoes/" + m2).with(gestor())).andExpect(status().isNoContent());

        // Diário de obra: um registro por dia, sem data futura
        mvc.perform(post(base + "/diario").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"data":"%s","climaManha":"BOM","climaTarde":"BOM","trabalhadores":5,"atividades":"x"}
                                """.formatted(java.time.LocalDate.now().plusDays(1))))
                .andExpect(status().isUnprocessableContent());
        long r1 = criar(base + "/diario", operador(), """
                {"data":"2026-12-01","climaManha":"BOM","climaTarde":"CHUVA","trabalhadores":12,
                 "atividades":"Concretagem da laje do 1º pavimento","ocorrencias":"Chuva às 15h parou a obra",
                 "responsavel":"Eng. Maria"}
                """);
        mvc.perform(post(base + "/diario").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"data":"2026-12-01","climaManha":"BOM","climaTarde":"BOM","trabalhadores":5,"atividades":"y"}
                                """))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Já há registro no diário para 01/12/2026. Altere o registro existente."));
        mvc.perform(put(base + "/diario/" + r1).with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"data":"2026-12-01","climaManha":"NUBLADO","climaTarde":"CHUVA","trabalhadores":14,
                                 "atividades":"Concretagem da laje do 1º pavimento"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trabalhadores").value(14))
                .andExpect(jsonPath("$.ocorrencias").doesNotExist());
        mvc.perform(get(base + "/diario").with(consulta()))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].climaManha").value("NUBLADO"));
        mvc.perform(delete(base + "/diario/" + r1).with(operador())).andExpect(status().isForbidden());
        mvc.perform(delete(base + "/diario/" + r1).with(gestor())).andExpect(status().isNoContent());

        // A obra (sem envio ao TCE-SP) ainda pode ser excluída com medições e cronograma
        mvc.perform(delete(base).with(gestor())).andExpect(status().isNoContent());
    }

    @Test
    void recebimentoEPainel() throws Exception {
        long ug = idUg("420101");
        long natureza = buscar("/api/v1/classificacoes-despesa", "NATUREZA", "codigo", "4.4.90.51");
        long modalidade = buscar("/api/v1/apoio-contratos", "MODALIDADE", "descricao", "Pregão Eletrônico");
        long f = criar("/api/v1/fornecedores", operador(),
                "{\"tipoPessoa\":\"JURIDICA\",\"documento\":\"66.554.400/0001-57\",\"nome\":\"Construtora Entrega Ltda\"}");
        long contrato = criar("/api/v1/contratos", operador(), """
                {"unidadeGestoraId":%d,"numero":3505,"ano":2026,"processoAdministrativo":"2026/0003505","situacao":"EM_EXECUCAO",
                 "objeto":"Reforma do anexo","formaContratacao":"LICITACAO","modalidadeId":%d,
                 "naturezaDespesaId":%d,"valorOriginal":2000000,"dataAssinatura":"2026-01-02",
                 "dataInicioVigencia":"2026-01-02","prazoVigencia":12,"unidadePrazo":"MESES","fornecedorIds":[%d]}
                """.formatted(ug, modalidade, natureza, f));
        long obra = criar("/api/v1/obras", operador(), """
                {"contratoId":%d,"nome":"Reforma do anexo","categoria":7,"tipoObraServico":101,"regimeExecucao":2,
                 "dataInicioObra":"2026-01-05","prazoExecucaoDias":100,
                 "enderecos":[{"municipioAudesp":7107,"descricao":"Rua B, 2","latitude":-23.56,"longitude":-46.65}]}
                """.formatted(contrato));
        String base = "/api/v1/obras/" + obra;
        mvc.perform(multipart(base + "/planilha")
                        .file(new MockMultipartFile("arquivo", "orcamento.xlsx", "application/octet-stream",
                                planilhaContratada("03/2026")))
                        .with(operador()))
                .andExpect(status().isOk());
        mvc.perform(put(base + "/cronograma").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"parcelas":[{"etapa":"1 - Serviços preliminares","mes":"2026-02","valor":125000},
                                             {"etapa":"2 - Estrutura","mes":"2026-03","valor":1875000}]}
                                """))
                .andExpect(status().isOk());
        criar(base + "/situacoes", operador(), "{\"codigo\":10,\"dataSituacao\":\"2026-01-05\"}");

        // Painel: prazo vencido, medido abaixo do previsto e diário vazio
        String painel = mvc.perform(get("/api/v1/obras/painel").with(consulta()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String linha = "$[?(@.id == %d)]".formatted(obra);
        assertThat(JsonPath.<List<Object>>read(painel, linha + ".dataPrevistaTermino")).containsExactly("2026-04-14");
        assertThat(JsonPath.<List<Number>>read(painel, linha + ".percentualPrevisto").getFirst().doubleValue()).isEqualTo(100.0);
        assertThat(JsonPath.<List<Number>>read(painel, linha + ".percentualMedido").getFirst().doubleValue()).isEqualTo(0.0);
        assertThat(JsonPath.<List<List<String>>>read(painel, linha + ".alertas").getFirst()).contains(
                "Prazo de execução vencido em 14/04/2026.",
                "Medido (0,0%) abaixo do previsto (100,0%).",
                "Diário de obra sem nenhum registro.");
        // com a diferença aceita em 100 pontos, o atraso da medição não vira alerta
        RegraDeTeste.com(jdbc, "OBRA_ALERTA_DESVIO", "100", () -> assertThat(alertasDe(linha))
                .noneMatch(a -> a.startsWith("Medido")).contains("Prazo de execução vencido em 14/04/2026."));
        criar(base + "/diario", operador(), "{\"data\":\"%s\",\"climaManha\":\"BOM\",\"climaTarde\":\"BOM\",\"trabalhadores\":5,\"atividades\":\"x\"}"
                .formatted(java.time.LocalDate.now().minusDays(5)));
        assertThat(alertasDe(linha)).noneMatch(a -> a.startsWith("Diário"));
        RegraDeTeste.com(jdbc, "OBRA_ALERTA_DIARIO", "4", () -> assertThat(alertasDe(linha))
                .anyMatch(a -> a.startsWith("Diário de obra sem registro desde")));

        // Recebimento: definitivo só depois do provisório; registrar só Gestor/Administrador
        mvc.perform(put(base + "/recebimento/definitivo").with(gestor()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dataRecebimento\":\"2026-07-10\",\"responsaveis\":\"Comissão\"}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Registre antes o recebimento provisório."));
        String provisorio = """
                {"dataComunicacao":"2026-05-10","dataRecebimento":"2026-06-01","responsaveis":"Eng. Ana Souza - fiscal do contrato",
                 "observacao":"Pintura da fachada com retoques","prazoDefinitivoDias":30}
                """;
        mvc.perform(put(base + "/recebimento/provisorio").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content(provisorio))
                .andExpect(status().isForbidden());
        mvc.perform(put(base + "/recebimento/provisorio").with(gestor()).contentType(MediaType.APPLICATION_JSON)
                        .content(provisorio))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provisorio.prazoDefinitivo").value("2026-07-01"))
                .andExpect(jsonPath("$.definitivo").doesNotExist())
                .andExpect(jsonPath("$.avisos[0]").value(org.hamcrest.Matchers.startsWith(
                        "O recebimento provisório foi feito 22 dias depois")))
                .andExpect(jsonPath("$.avisos[1]").value("O prazo para o recebimento definitivo venceu em 01/07/2026."));
        painel = mvc.perform(get("/api/v1/obras/painel").with(consulta())).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<List<String>>>read(painel, linha + ".alertas").getFirst())
                .contains("Recebimento definitivo atrasado (prazo 01/07/2026).")
                .doesNotContain("Prazo de execução vencido em 14/04/2026.");

        mvc.perform(put(base + "/recebimento/definitivo").with(gestor()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dataRecebimento\":\"2026-05-30\",\"responsaveis\":\"Comissão\"}"))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(put(base + "/recebimento/definitivo").with(gestor()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"dataRecebimento\":\"2026-07-10\",\"responsaveis\":\"Comissão\",\"garantiaAnos\":3}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("no mínimo 5 anos")));
        mvc.perform(put(base + "/recebimento/definitivo").with(administrador()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"dataRecebimento":"2026-07-10","responsaveis":"João Lima - presidente; Rita Alves - membro",
                                 "registrarEncerramento":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.definitivo.garantiaAnos").value(5))
                .andExpect(jsonPath("$.definitivo.garantiaAte").value("2031-07-10"))
                .andExpect(jsonPath("$.avisos").value(org.hamcrest.Matchers.hasItem(
                        "O recebimento definitivo foi feito depois do prazo (01/07/2026).")));
        mvc.perform(get(base + "/situacoes").with(consulta()))
                .andExpect(jsonPath("$[0].codigo").value(90))
                .andExpect(jsonPath("$[0].dataSituacao").value("2026-07-10"));
        painel = mvc.perform(get("/api/v1/obras/painel").with(consulta())).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(painel, linha + ".grupo")).containsExactly("ENCERRADA");
        assertThat(JsonPath.<List<String>>read(painel, linha + ".garantiaAte")).containsExactly("2031-07-10");

        byte[] termo = mvc.perform(get(base + "/recebimento/definitivo/termo").with(consulta()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        try (var doc = new org.apache.poi.xwpf.usermodel.XWPFDocument(new ByteArrayInputStream(termo))) {
            assertThat(doc.getParagraphs().getFirst().getText()).isEqualTo("TERMO DE RECEBIMENTO DEFINITIVO DE OBRA");
            assertThat(doc.getParagraphs().stream().map(p -> p.getText()).toList()).contains("João Lima - presidente",
                    "Rita Alves - membro");
        }

        // Excluir: o provisório só depois do definitivo; só Gestor/Administrador
        mvc.perform(delete(base + "/recebimento/provisorio").with(gestor())).andExpect(status().isUnprocessableContent());
        mvc.perform(delete(base + "/recebimento/definitivo").with(operador())).andExpect(status().isForbidden());
        mvc.perform(delete(base + "/recebimento/definitivo").with(gestor())).andExpect(status().isNoContent());
        mvc.perform(get(base + "/recebimento").with(consulta())).andExpect(jsonPath("$.definitivo").doesNotExist());
    }

    private List<String> alertasDe(String linha) throws Exception {
        return JsonPath.<List<List<String>>>read(mvc.perform(get("/api/v1/obras/painel").with(consulta())).andReturn()
                .getResponse().getContentAsString(), linha + ".alertas").getFirst();
    }
}
