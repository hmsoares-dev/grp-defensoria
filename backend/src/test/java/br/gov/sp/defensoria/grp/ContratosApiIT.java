package br.gov.sp.defensoria.grp;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Módulo de Contratos, etapa 1: fornecedores, contrato, vencimento, gestores/fiscais e anexos. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ClassificacaoApiIT.Banco.class)
class ContratosApiIT {

    @Autowired
    MockMvc mvc;

    static RequestPostProcessor operador() {
        return jwt().jwt(j -> j.subject("operador.contratos")).authorities(new SimpleGrantedAuthority("ROLE_OPERADOR"));
    }

    static RequestPostProcessor gestor() {
        return jwt().jwt(j -> j.subject("gestor.contratos")).authorities(new SimpleGrantedAuthority("ROLE_GESTOR"));
    }

    static RequestPostProcessor consulta() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_CONSULTA"));
    }

    private long idApoio(String tipo, String descricao) throws Exception {
        String json = mvc.perform(get("/api/v1/apoio-contratos").param("tipo", tipo).with(consulta()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Integer> ids = JsonPath.read(json, "$[?(@.descricao == '" + descricao + "')].id");
        return ids.getFirst();
    }

    private long idUg(String codigo) throws Exception {
        String json = mvc.perform(get("/api/v1/unidades-gestoras").with(consulta()))
                .andReturn().getResponse().getContentAsString();
        List<Integer> ids = JsonPath.read(json, "$[?(@.codigo == '" + codigo + "')].id");
        return ids.getFirst();
    }

    private long criar(String url, RequestPostProcessor quem, String corpo) throws Exception {
        String json = mvc.perform(post(url).with(quem).contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Integer) JsonPath.read(json, "$.id")).longValue();
    }

    private long fornecedor(String cnpj, String nome) throws Exception {
        return criar("/api/v1/fornecedores", operador(), """
                {"tipoPessoa":"JURIDICA","documento":"%s","nome":"%s","uf":"sp","cep":"01310-100"}
                """.formatted(cnpj, nome));
    }

    private String contrato(long ug, int numero, long fornecedorId, LocalDate inicio, int prazo, String unidade,
                            String extra) throws Exception {
        long modalidade = idApoio("MODALIDADE", "Pregão Eletrônico");
        return """
                {"unidadeGestoraId":%d,"numero":%d,"ano":2026,"processoAdministrativo":"9974/2026",
                 "situacao":"EM_EXECUCAO","objeto":"Fornecimento de mobiliário","formaContratacao":"LICITACAO",
                 "modalidadeId":%d,"valorOriginal":125000.50,"dataInicioVigencia":"%s","prazoVigencia":%d,
                 "unidadePrazo":"%s","fornecedorIds":[%d]%s}
                """.formatted(ug, numero, modalidade, inicio, prazo, unidade, fornecedorId, extra);
    }

    @Test
    void fornecedorValidaDocumentoENaoRepete() throws Exception {
        mvc.perform(post("/api/v1/fornecedores").with(operador()).contentType(MediaType.APPLICATION_JSON).content("""
                        {"tipoPessoa":"JURIDICA","documento":"11.222.333/0001-80","nome":"CNPJ errado"}
                        """))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("CNPJ inválido."));

        long id = fornecedor("11.222.333/0001-81", "Fornecedor de Teste Ltda");
        mvc.perform(get("/api/v1/fornecedores/" + id).with(consulta()))
                .andExpect(jsonPath("$.documento").value("11222333000181"))
                .andExpect(jsonPath("$.uf").value("SP"))
                .andExpect(jsonPath("$.cep").value("01310100"));

        mvc.perform(post("/api/v1/fornecedores").with(operador()).contentType(MediaType.APPLICATION_JSON).content("""
                        {"tipoPessoa":"JURIDICA","documento":"11222333000181","nome":"Repetido"}
                        """))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Já existe fornecedor com esse CNPJ."));

        mvc.perform(get("/api/v1/fornecedores").param("termo", "222.333").with(consulta()))
                .andExpect(jsonPath("$[*].nome", contains("Fornecedor de Teste Ltda")));

        mvc.perform(post("/api/v1/fornecedores").with(consulta()).contentType(MediaType.APPLICATION_JSON).content("""
                        {"tipoPessoa":"FISICA","documento":"529.982.247-25","nome":"Sem permissão"}
                        """))
                .andExpect(status().isForbidden());
    }

    @Test
    void contratoCalculaDataFinalEAvisoDeVencimento() throws Exception {
        long ug = idUg("420101");
        long f = fornecedor("45.997.418/0001-53", "Móveis Contrato Ltda");
        LocalDate hoje = LocalDate.now();

        // 12 meses a partir de hoje - 11 meses + 10 dias: termina em ~40 dias -> faixa de 31 a 75 dias
        LocalDate inicio = hoje.minusMonths(11).plusDays(10);
        String json = mvc.perform(post("/api/v1/contratos").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content(contrato(ug, 1015, f, inicio, 12, "MESES", "")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.numeroFormatado").value("0000001015/2026"))
                .andExpect(jsonPath("$.dataFinal").value(inicio.plusMonths(12).minusDays(1).toString()))
                .andExpect(jsonPath("$.alerta").value("DE_31_A_75_DIAS"))
                .andExpect(jsonPath("$.fornecedores[0].nome").value("Móveis Contrato Ltda"))
                .andReturn().getResponse().getContentAsString();
        long id = ((Integer) JsonPath.read(json, "$.id")).longValue();

        // mesmo número, ano e UG: não pode repetir
        mvc.perform(post("/api/v1/contratos").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content(contrato(ug, 1015, f, inicio, 12, "MESES", "")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Já existe o contrato 1015/2026 nessa Unidade Gestora."));

        // em dias: 20 dias a partir de hoje -> até 30 dias
        mvc.perform(post("/api/v1/contratos").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content(contrato(ug, 1016, f, hoje, 20, "DIAS", "")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.dataFinal").value(hoje.plusDays(19).toString()))
                .andExpect(jsonPath("$.diasParaVencimento").value(19))
                .andExpect(jsonPath("$.alerta").value("ATE_30_DIAS"));

        mvc.perform(get("/api/v1/contratos").param("fornecedor", "móveis contrato").param("vencendoEmDias", "30")
                        .with(consulta()))
                .andExpect(jsonPath("$[*].numero", contains(1016)));

        // encerrado não gera aviso
        mvc.perform(put("/api/v1/contratos/" + id).with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content(contrato(ug, 1015, f, inicio, 12, "MESES", "").replace("EM_EXECUCAO", "ENCERRADO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alerta").doesNotExist());

        mvc.perform(get("/api/v1/contratos/vencimentos").with(consulta()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.porFaixa.ATE_30_DIAS").isNumber());
    }

    @Test
    void contratoValidaRegrasDeLicitacaoReajusteGarantiaERateio() throws Exception {
        long ug = idUg("420030");
        long f = fornecedor("11.444.777/0001-61", "Regras Ltda");
        LocalDate inicio = LocalDate.of(2026, 1, 1);
        long classificacao = idApoio("CLASSIFICACAO", "Limpeza");

        mvc.perform(post("/api/v1/contratos").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content(contrato(ug, 1, f, inicio, 12, "MESES", ",\"comReajuste\":true")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Contrato com reajuste: informe o índice e o mês de reajuste."));

        mvc.perform(post("/api/v1/contratos").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content(contrato(ug, 1, f, inicio, 12, "MESES", ",\"comGarantia\":true")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail")
                        .value("Contrato com garantia: informe o percentual e a modalidade da garantia."));

        mvc.perform(post("/api/v1/contratos").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content(contrato(ug, 1, f, inicio, 12, "MESES", ",\"rateioCentrosCusto\":true")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail")
                        .value("Para ratear entre centros de custo, informe ao menos dois centros de custo."));

        // um item de outra lista no lugar da classificação é recusado
        mvc.perform(post("/api/v1/contratos").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content(contrato(ug, 1, f, inicio, 12, "MESES",
                                ",\"classificacaoId\":" + idApoio("MODALIDADE", "Convite"))))
                .andExpect(status().isUnprocessableContent());

        mvc.perform(post("/api/v1/contratos").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content(contrato(ug, 1, f, inicio, 12, "MESES", ",\"fornecedorIds\":[]")
                                .replace(",\"fornecedorIds\":[" + f + "]", "")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.fornecedorIds").value("Informe ao menos um fornecedor"));

        long indice = idApoio("INDICE_REAJUSTE", "IPCA/IBGE");
        long garantia = idApoio("MODALIDADE_GARANTIA", "Seguro garantia");
        mvc.perform(post("/api/v1/contratos").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content(contrato(ug, 1, f, inicio, 12, "MESES", """
                                ,"classificacaoId":%d,"comReajuste":true,"indiceReajusteId":%d,"mesReajuste":1,
                                "comGarantia":true,"garantiaPercentual":5,"garantiaModalidadeId":%d
                                """.formatted(classificacao, indice, garantia))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.classificacao.descricao").value("Limpeza"))
                .andExpect(jsonPath("$.indiceReajuste.descricao").value("IPCA/IBGE"))
                .andExpect(jsonPath("$.garantiaModalidade.descricao").value("Seguro garantia"))
                .andExpect(jsonPath("$.dataFinal").value("2026-12-31"));
    }

    @Test
    void apoioSoGestorEGestoresFiscaisEAnexos() throws Exception {
        mvc.perform(post("/api/v1/apoio-contratos").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"CENTRO_CUSTO\",\"descricao\":\"CTI\"}"))
                .andExpect(status().isForbidden());
        long cc1 = criar("/api/v1/apoio-contratos", gestor(), "{\"tipo\":\"CENTRO_CUSTO\",\"descricao\":\"CTI\"}");
        long cc2 = criar("/api/v1/apoio-contratos", gestor(),
                "{\"tipo\":\"CENTRO_CUSTO\",\"descricao\":\"Coordenadoria de Gestão de Pessoas\"}");
        mvc.perform(post("/api/v1/apoio-contratos").with(gestor()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"CENTRO_CUSTO\",\"descricao\":\"cti\"}"))
                .andExpect(status().isUnprocessableContent());

        long ug = idUg("420031");
        long f = fornecedor("33.000.167/0001-01", "Anexos Ltda");
        long id = criar("/api/v1/contratos", operador(), contrato(ug, 7, f, LocalDate.of(2026, 3, 1), 6, "MESES",
                ",\"rateioCentrosCusto\":true,\"centroCustoIds\":[%d,%d]".formatted(cc1, cc2)));
        mvc.perform(get("/api/v1/contratos").param("centroCustoId", String.valueOf(cc1)).with(consulta()))
                .andExpect(jsonPath("$[*].id", contains((int) id)));

        long r = criar("/api/v1/contratos/" + id + "/responsaveis", operador(), """
                {"papel":"FISCAL","nome":"Maria Fiscal","identificacao":"12345","centroCustoId":%d,
                 "dataPublicacao":"2026-03-05"}
                """.formatted(cc1));
        mvc.perform(get("/api/v1/contratos/" + id + "/responsaveis").with(consulta()))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].centroCusto.descricao").value("CTI"));
        mvc.perform(delete("/api/v1/responsaveis/" + r).with(operador())).andExpect(status().isNoContent());

        long tipo = idApoio("TIPO_ANEXO", "Contrato assinado");
        var arquivo = new MockMultipartFile("arquivo", "contrato.pdf", "application/pdf", "PDF de teste".getBytes());
        String json = mvc.perform(multipart("/api/v1/contratos/" + id + "/anexos").file(arquivo)
                        .param("titulo", "Contrato 7/2026").param("tipoAnexoId", String.valueOf(tipo)).with(operador()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.criadoPor").value("operador.contratos"))
                .andReturn().getResponse().getContentAsString();
        long anexo = ((Integer) JsonPath.read(json, "$.id")).longValue();

        mvc.perform(get("/api/v1/anexos/" + anexo + "/arquivo").with(consulta()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andExpect(content().bytes("PDF de teste".getBytes()));

        mvc.perform(post("/api/v1/anexos/" + anexo + "/desativacao").with(operador())).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/anexos/" + anexo + "/desativacao").with(gestor()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ativo").value(false))
                .andExpect(jsonPath("$.desativadoPor").value("gestor.contratos"));
    }
}
