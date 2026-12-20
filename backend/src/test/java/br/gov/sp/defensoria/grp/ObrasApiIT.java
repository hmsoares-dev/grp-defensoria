package br.gov.sp.defensoria.grp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.Test;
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
}
