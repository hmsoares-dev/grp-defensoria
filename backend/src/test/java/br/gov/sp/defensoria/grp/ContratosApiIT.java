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

/** Módulo de Contratos: fornecedores, contrato, vencimento, aditivos/reajustes, gestores/fiscais e anexos. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ClassificacaoApiIT.Banco.class)
class ContratosApiIT {

    @Autowired
    MockMvc mvc;
    @Autowired
    org.springframework.jdbc.core.JdbcTemplate jdbc;

    static RequestPostProcessor operador() {
        return jwt().jwt(j -> j.subject("operador.contratos")).authorities(new SimpleGrantedAuthority("ROLE_OPERADOR"));
    }

    static RequestPostProcessor gestor() {
        return jwt().jwt(j -> j.subject("gestor.contratos")).authorities(new SimpleGrantedAuthority("ROLE_GESTOR"));
    }

    static RequestPostProcessor administrador() {
        return jwt().jwt(j -> j.subject("admin.contratos")).authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR"));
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
                {"unidadeGestoraId":%d,"numero":%d,"ano":2026,"processoAdministrativo":"2026/0009974",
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

        // CNPJ alfanumérico (exemplo da Receita Federal: 12.ABC.345/01DE-35)
        mvc.perform(post("/api/v1/fornecedores").with(operador()).contentType(MediaType.APPLICATION_JSON).content("""
                        {"tipoPessoa":"JURIDICA","documento":"12.ABC.345/01DE-34","nome":"Alfa errado"}
                        """))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("CNPJ inválido."));
        long alfa = fornecedor("12.abc.345/01de-35", "Fornecedor Alfanumérico Ltda");
        mvc.perform(get("/api/v1/fornecedores/" + alfa).with(consulta()))
                .andExpect(jsonPath("$.documento").value("12ABC34501DE35"));
        mvc.perform(get("/api/v1/fornecedores").param("termo", "abc.345").with(consulta()))
                .andExpect(jsonPath("$[*].nome", contains("Fornecedor Alfanumérico Ltda")));

        mvc.perform(post("/api/v1/fornecedores").with(consulta()).contentType(MediaType.APPLICATION_JSON).content("""
                        {"tipoPessoa":"FISICA","documento":"529.982.247-25","nome":"Sem permissão"}
                        """))
                .andExpect(status().isForbidden());
    }

    @Test
    void processoNoFormatoDatasNaoFuturasEFormasDeContratacao() throws Exception {
        long ug = idUg("420101");
        long f = fornecedor("19.131.243/0001-97", "Formato Ltda");
        LocalDate hoje = LocalDate.now();

        mvc.perform(post("/api/v1/contratos").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content(contrato(ug, 5001, f, hoje, 12, "MESES", "").replace("2026/0009974", "9974/2026")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.campos.processoAdministrativo").value("Use o formato AAAA/NNNNNNN (ex.: 2026/0014587)"));

        mvc.perform(post("/api/v1/contratos").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content(contrato(ug, 5001, f, hoje.plusDays(1), 12, "MESES", "")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("A data de início da vigência não pode ser futura."));
        mvc.perform(post("/api/v1/contratos").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content(contrato(ug, 5001, f, hoje, 12, "MESES", ",\"dataAssinatura\":\"%s\"".formatted(hoje.plusDays(1)))))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("A data de assinatura não pode ser futura."));
        mvc.perform(post("/api/v1/contratos").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content(contrato(ug, 5001, f, hoje, 12, "MESES", ",\"dataPublicacao\":\"%s\"".formatted(hoje.plusDays(1)))))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("A data de publicação não pode ser futura."));

        for (String forma : List.of("DISPENSA", "INEXIGIBILIDADE")) {
            int numero = forma.equals("DISPENSA") ? 5002 : 5003;
            String corpo = contrato(ug, numero, f, hoje, 12, "MESES", "")
                    .replace("\"formaContratacao\":\"LICITACAO\"", "\"formaContratacao\":\"" + forma + "\"");
            mvc.perform(post("/api/v1/contratos").with(operador()).contentType(MediaType.APPLICATION_JSON).content(corpo))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.formaContratacao").value(forma))
                    .andExpect(jsonPath("$.processoAdministrativo").value("2026/0009974"))
                    .andExpect(jsonPath("$.processoPiloto").doesNotExist());
        }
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
                .andExpect(jsonPath("$.alerta").value("FAIXA_2"))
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
                .andExpect(jsonPath("$.alerta").value("FAIXA_1"));

        mvc.perform(get("/api/v1/contratos").param("fornecedor", "móveis contrato").param("vencendoEmDias", "30")
                        .with(consulta()))
                .andExpect(jsonPath("$[*].numero", contains(1016)));

        // a cor muda com a regra em Tabelas, sem mexer no contrato (id termina em ~40 dias)
        RegraDeTeste.com(jdbc, "CONTRATO_AVISO_VENCIMENTO_1", "60", () -> mvc.perform(get("/api/v1/contratos/" + id).with(consulta()))
                .andExpect(jsonPath("$.alerta").value("FAIXA_1")));
        mvc.perform(get("/api/v1/contratos/" + id).with(consulta())).andExpect(jsonPath("$.alerta").value("FAIXA_2"));

        // encerrado não gera aviso
        mvc.perform(put("/api/v1/contratos/" + id).with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content(contrato(ug, 1015, f, inicio, 12, "MESES", "").replace("EM_EXECUCAO", "ENCERRADO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.alerta").doesNotExist());

        mvc.perform(get("/api/v1/contratos/vencimentos").with(consulta()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.porFaixa.FAIXA_1").isNumber());
    }

    @Test
    void garantiaAvisaVencimentoERenovaPeloAditivo() throws Exception {
        long ug = idUg("420101");
        long f = fornecedor("33.400.689/0001-09", "Garantia Ltda");
        long modalidade = idApoio("MODALIDADE_GARANTIA", "Seguro garantia");
        LocalDate hoje = LocalDate.now();
        String garantia = ",\"comGarantia\":true,\"garantiaPercentual\":5,\"garantiaModalidadeId\":" + modalidade
                + ",\"garantiaDataRecebimento\":\"" + hoje.minusDays(5) + "\"";

        // validade antes do recebimento não existe
        mvc.perform(post("/api/v1/contratos").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content(contrato(ug, 3001, f, hoje, 24, "MESES",
                                garantia + ",\"garantiaDataValidade\":\"" + hoje.minusDays(6) + "\"")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("A validade da garantia não pode ser anterior ao recebimento."));

        // contrato de 24 meses com garantia que vence em 40 dias: só a garantia avisa
        String corpo = contrato(ug, 3001, f, hoje, 24, "MESES",
                garantia + ",\"garantiaDataValidade\":\"" + hoje.plusDays(40) + "\"");
        long id = criar("/api/v1/contratos", operador(), corpo);
        mvc.perform(get("/api/v1/contratos/" + id).with(consulta()))
                .andExpect(jsonPath("$.alerta").doesNotExist())
                .andExpect(jsonPath("$.garantiaDataValidade").value(hoje.plusDays(40).toString()))
                .andExpect(jsonPath("$.garantia.diasParaVencimento").value(40))
                .andExpect(jsonPath("$.garantia.alerta").value("FAIXA_2"))
                .andExpect(jsonPath("$.garantia.terminaAntesDoContrato").value(true));

        // a cor segue a regra da garantia em Tabelas, e não a do contrato
        RegraDeTeste.com(jdbc, "CONTRATO_AVISO_VENCIMENTO_1", "60", () -> mvc.perform(get("/api/v1/contratos/" + id).with(consulta()))
                .andExpect(jsonPath("$.garantia.alerta").value("FAIXA_2")));
        RegraDeTeste.com(jdbc, "GARANTIA_AVISO_VENCIMENTO_1", "60", () -> mvc.perform(get("/api/v1/contratos/" + id).with(consulta()))
                .andExpect(jsonPath("$.garantia.alerta").value("FAIXA_1")));

        // já vencida, sem validade e sem garantia
        long vencida = criar("/api/v1/contratos", operador(), contrato(ug, 3002, f, hoje, 24, "MESES",
                garantia + ",\"garantiaDataValidade\":\"" + hoje.minusDays(1) + "\""));
        long semValidade = criar("/api/v1/contratos", operador(), contrato(ug, 3003, f, hoje, 24, "MESES", garantia));
        long semGarantia = criar("/api/v1/contratos", operador(), contrato(ug, 3004, f, hoje, 24, "MESES", ""));
        mvc.perform(get("/api/v1/contratos/" + semValidade).with(consulta()))
                .andExpect(jsonPath("$.garantia.validade").doesNotExist())
                .andExpect(jsonPath("$.garantia.alerta").doesNotExist())
                .andExpect(jsonPath("$.garantia.terminaAntesDoContrato").value(false));
        mvc.perform(get("/api/v1/contratos/" + semGarantia).with(consulta()))
                .andExpect(jsonPath("$.garantia").doesNotExist());
        pesquisaGarantia("garantiaVencendoEmDias", "60", id);
        pesquisaGarantia("garantiaVencendoEmDias", "39");
        pesquisaGarantia("garantia", "VENCIDA", vencida);
        pesquisaGarantia("garantia", "SEM_VALIDADE", semValidade);

        // na Tela inicial a vencida vem primeiro
        mvc.perform(get("/api/v1/contratos/vencimentos-garantia").with(consulta()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.porFaixa.VENCIDO").value(1))
                .andExpect(jsonPath("$.porFaixa.FAIXA_2").value(1))
                .andExpect(jsonPath("$.proximos[*].numero", contains(3002, 3001)))
                .andExpect(jsonPath("$.semValidade").isNumber());

        // renovação pelo aditivo: passa a valer a validade mais distante
        long tipo = idApoio("TIPO_ADITIVO", "Substituição de garantia de execução");
        long aditivo = criar("/api/v1/contratos/" + id + "/aditivos", operador(), """
                {"especie":"ADITIVO","nome":"1º Termo Aditivo","tipoAditivoId":%d,"valor":0,"comGarantia":true,
                 "garantiaPercentual":5,"garantiaModalidadeId":%d,"garantiaDataValidade":"%s"}
                """.formatted(tipo, modalidade, hoje.plusMonths(30)));
        mvc.perform(get("/api/v1/contratos/" + id).with(consulta()))
                .andExpect(jsonPath("$.garantia.validade").value(hoje.plusMonths(30).toString()))
                .andExpect(jsonPath("$.garantia.alerta").doesNotExist())
                .andExpect(jsonPath("$.garantia.terminaAntesDoContrato").value(false));

        // sem a renovação, o aviso volta; com o contrato encerrado, não avisa
        mvc.perform(delete("/api/v1/aditivos/" + aditivo).with(gestor())).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/contratos/" + id).with(consulta())).andExpect(jsonPath("$.garantia.alerta").value("FAIXA_2"));
        mvc.perform(put("/api/v1/contratos/" + id).with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content(corpo.replace("EM_EXECUCAO", "ENCERRADO")))
                .andExpect(jsonPath("$.garantia.alerta").doesNotExist());

        // sem marcar que há devolução, a data é ignorada
        mvc.perform(put("/api/v1/contratos/" + id).with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content(corpo.replace("\"comGarantia\":true", "\"comGarantia\":true,\"garantiaDataDevolucao\":\"" + hoje + "\"")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.garantiaComDevolucao").value(false))
                .andExpect(jsonPath("$.garantiaDataDevolucao").doesNotExist())
                .andExpect(jsonPath("$.garantia.alerta").value("FAIXA_2"));

        // com devolução marcada, a data é opcional: sem ela a garantia continua valendo e avisando
        String comDevolucao = corpo.replace("\"comGarantia\":true", "\"comGarantia\":true,\"garantiaComDevolucao\":true");
        mvc.perform(put("/api/v1/contratos/" + id).with(operador()).contentType(MediaType.APPLICATION_JSON).content(comDevolucao))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.garantiaComDevolucao").value(true))
                .andExpect(jsonPath("$.garantia.alerta").value("FAIXA_2"));
        mvc.perform(put("/api/v1/contratos/" + id).with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content(comDevolucao.replace("\"comGarantia\":true", "\"comGarantia\":true,\"garantiaDataDevolucao\":\"" + hoje + "\"")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.garantiaDataDevolucao").value(hoje.toString()))
                .andExpect(jsonPath("$.garantia").doesNotExist());
    }

    private void pesquisaGarantia(String filtro, String valor, long... esperados) throws Exception {
        mvc.perform(get("/api/v1/contratos").param("fornecedor", "Garantia Ltda").param(filtro, valor).with(consulta()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(esperados.length)))
                .andExpect(jsonPath("$[*].id", org.hamcrest.Matchers.is(
                        java.util.Arrays.stream(esperados).mapToObj(i -> (int) i).toList())));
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
    void apoioSoAdministradorEGestoresFiscaisEAnexos() throws Exception {
        mvc.perform(post("/api/v1/apoio-contratos").with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"CENTRO_CUSTO\",\"descricao\":\"CTI\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/apoio-contratos").with(gestor()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"CENTRO_CUSTO\",\"descricao\":\"CTI\"}"))
                .andExpect(status().isForbidden());
        long cc1 = criar("/api/v1/apoio-contratos", administrador(), "{\"tipo\":\"CENTRO_CUSTO\",\"descricao\":\"CTI\"}");
        long cc2 = criar("/api/v1/apoio-contratos", administrador(),
                "{\"tipo\":\"CENTRO_CUSTO\",\"descricao\":\"Coordenadoria de Gestão de Pessoas\"}");
        mvc.perform(post("/api/v1/apoio-contratos").with(administrador()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tipo\":\"CENTRO_CUSTO\",\"descricao\":\"cti\"}"))
                .andExpect(status().isUnprocessableContent());

        long ug = idUg("420031");
        long f = fornecedor("33.000.167/0001-01", "Anexos Ltda");
        long id = criar("/api/v1/contratos", operador(), contrato(ug, 7, f, LocalDate.of(2026, 3, 1), 6, "MESES",
                ",\"rateioCentrosCusto\":true,\"centroCustoIds\":[%d,%d]".formatted(cc1, cc2)));
        mvc.perform(get("/api/v1/contratos").param("centroCustoId", String.valueOf(cc1)).with(consulta()))
                .andExpect(jsonPath("$[*].id", contains((int) id)));

        long r = criar("/api/v1/contratos/" + id + "/responsaveis", operador(), """
                {"papel":"FISCAL_TECNICO","nome":"Maria Fiscal","identificacao":"12345","centroCustoId":%d,"dataInicio":"2026-03-05",
                 "dataPublicacao":"2026-03-05"}
                """.formatted(cc1));
        mvc.perform(get("/api/v1/contratos/" + id + "/responsaveis").with(consulta()))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].centroCusto.descricao").value("CTI"));
        // Unidade em que o servidor trabalha: vem do cadastro e aparece na página da Unidade
        String fiscal = "{\"papel\":\"FISCAL_TECNICO\",\"nome\":\"Maria Fiscal\",\"dataInicio\":\"2026-03-05\",\"unidadeId\":%d}";
        Integer unidade = jdbc.queryForObject("SELECT id FROM unidades.unidade WHERE codigo = 'SOROCABA'", Integer.class);
        mvc.perform(put("/api/v1/responsaveis/" + r).with(operador()).contentType(MediaType.APPLICATION_JSON).content(fiscal.formatted(-1))).andExpect(status().isUnprocessableContent());
        mvc.perform(put("/api/v1/responsaveis/" + r).with(operador()).contentType(MediaType.APPLICATION_JSON).content(fiscal.formatted(unidade))).andExpect(status().isOk())
                .andExpect(jsonPath("$.unidade").value("Unidade Sorocaba"));
        mvc.perform(get("/api/v1/unidades/" + unidade).with(consulta())).andExpect(status().isOk())
                .andExpect(jsonPath("$.usos.responsaveis[0].nome").value("Maria Fiscal"))
                .andExpect(jsonPath("$.usos.responsaveis[0].papel").value("FISCAL_TECNICO"));
        mvc.perform(delete("/api/v1/responsaveis/" + r).with(operador())).andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/responsaveis/" + r).with(gestor())).andExpect(status().isNoContent());

        long tipo = idApoio("TIPO_ANEXO", "Contrato assinado");
        var arquivo = new MockMultipartFile("arquivo", "contrato.pdf", "application/pdf", "%PDF-1.4 teste".getBytes());
        String json = mvc.perform(multipart("/api/v1/contratos/" + id + "/anexos").file(arquivo)
                        .param("titulo", "Contrato 7/2026").param("tipoAnexoId", String.valueOf(tipo)).with(operador()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.criadoPor").value("operador.contratos"))
                .andReturn().getResponse().getContentAsString();
        long anexo = ((Integer) JsonPath.read(json, "$.id")).longValue();

        mvc.perform(get("/api/v1/anexos/" + anexo + "/arquivo").with(consulta()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andExpect(content().bytes("%PDF-1.4 teste".getBytes()));

        mvc.perform(put("/api/v1/anexos/" + anexo).with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"titulo\":\"  Contrato 7/2026 assinado \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.titulo").value("Contrato 7/2026 assinado"));
        mvc.perform(put("/api/v1/anexos/" + anexo).with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"titulo\":\" \"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/v1/anexos/" + anexo).with(consulta()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"titulo\":\"X\"}"))
                .andExpect(status().isForbidden());

        mvc.perform(post("/api/v1/anexos/" + anexo + "/desativacao").with(operador())).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/anexos/" + anexo + "/desativacao").with(gestor()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ativo").value(false))
                .andExpect(jsonPath("$.desativadoPor").value("gestor.contratos"));
    }

    @Test
    void tiposDeAditivoSaoOs17DoSistemaAtualEPodemSerExcluidosSeNaoUsados() throws Exception {
        mvc.perform(get("/api/v1/apoio-contratos").param("tipo", "TIPO_ADITIVO").with(consulta()))
                .andExpect(jsonPath("$", hasSize(17)))
                .andExpect(jsonPath("$[?(@.descricao == 'Reajustamento de preços')]", hasSize(1)))
                .andExpect(jsonPath("$[?(@.descricao == 'Substituição de garantia de execução')]", hasSize(1)))
                .andExpect(jsonPath("$[?(@.descricao == 'Supressão de valor')]", hasSize(0)));

        long novo = criar("/api/v1/apoio-contratos", administrador(),
                "{\"tipo\":\"TIPO_ADITIVO\",\"descricao\":\"Tipo provisório\"}");
        mvc.perform(delete("/api/v1/apoio-contratos/" + novo).with(gestor())).andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/apoio-contratos/" + novo).with(administrador())).andExpect(status().isNoContent());

        // em uso: não exclui, orienta a desativar
        long ug = idUg("420101");
        long f = fornecedor("26.587.364/0001-03", "Tipo em Uso Ltda");
        long id = criar("/api/v1/contratos", operador(), contrato(ug, 6001, f, LocalDate.of(2026, 1, 1), 12, "MESES", ""));
        long emUso = criar("/api/v1/apoio-contratos", administrador(),
                "{\"tipo\":\"TIPO_ADITIVO\",\"descricao\":\"Tipo em uso\"}");
        criar("/api/v1/contratos/" + id + "/aditivos", operador(), """
                {"especie":"ADITIVO","nome":"1º Termo Aditivo","tipoAditivoId":%d,"valor":0}
                """.formatted(emUso));
        mvc.perform(delete("/api/v1/apoio-contratos/" + emUso).with(administrador()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.startsWith("Este item já é usado")));
        mvc.perform(get("/api/v1/apoio-contratos").param("tipo", "TIPO_ADITIVO").with(consulta()))
                .andExpect(jsonPath("$[?(@.descricao == 'Tipo em uso')]", hasSize(1)));
    }

    @Test
    void aditivosProrrogamEAtualizamValorEReajusteAplicaIndice() throws Exception {
        long ug = idUg("420101");
        long f = fornecedor("60.701.190/0001-04", "Aditivos Ltda");
        // 125.000,50 de 01/01/2026 a 31/12/2026
        long id = criar("/api/v1/contratos", operador(),
                contrato(ug, 2001, f, LocalDate.of(2026, 1, 1), 12, "MESES", ""));
        long prorrogacao = idApoio("TIPO_ADITIVO", "Acréscimo de valor por aumento de quantitativo");
        long supressao = idApoio("TIPO_ADITIVO", "Redução de valor por supressão de quantitativo");
        long indice = idApoio("INDICE_REAJUSTE", "IPCA/IBGE");

        // 1º aditivo: + 25.000,10 (20%) e mais 12 meses a partir de 01/01/2027
        long a1 = criar("/api/v1/contratos/" + id + "/aditivos", operador(), """
                {"especie":"ADITIVO","nome":"1º Termo Aditivo","tipoAditivoId":%d,"valor":25000.10,
                 "dataAssinatura":"2026-12-10","dataInicioVigencia":"2027-01-01","prazoVigencia":12,
                 "unidadePrazo":"MESES"}
                """.formatted(prorrogacao));
        mvc.perform(get("/api/v1/contratos/" + id).with(consulta()))
                .andExpect(jsonPath("$.dataFinal").value("2026-12-31"))
                .andExpect(jsonPath("$.dataFinalAtual").value("2027-12-31"))
                .andExpect(jsonPath("$.valorAtual").value(150000.60));

        // reajuste não prorroga
        mvc.perform(post("/api/v1/contratos/" + id + "/aditivos").with(operador())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"especie":"REAJUSTE","nome":"Reajuste 2027","indiceReajusteId":%d,
                                 "percentualIndice":4.5,"valor":100,"dataInicioVigencia":"2027-01-01",
                                 "prazoVigencia":1,"unidadePrazo":"MESES"}
                                """.formatted(indice)))
                .andExpect(status().isUnprocessableContent());
        criar("/api/v1/contratos/" + id + "/aditivos", operador(), """
                {"especie":"REAJUSTE","nome":"Reajuste 2027","indiceReajusteId":%d,"percentualIndice":4.5,
                 "valor":6750.03}
                """.formatted(indice));

        // 2º aditivo: acréscimo que passa de 25% (só aviso) e supressão
        long a2 = criar("/api/v1/contratos/" + id + "/aditivos", operador(), """
                {"especie":"ADITIVO","nome":"2º Termo Aditivo","tipoAditivoId":%d,"valor":10000}
                """.formatted(prorrogacao));
        criar("/api/v1/contratos/" + id + "/aditivos", operador(), """
                {"especie":"ADITIVO","nome":"3º Termo Aditivo","tipoAditivoId":%d,"valor":-5000}
                """.formatted(supressao));
        mvc.perform(get("/api/v1/contratos/" + id + "/aditivos").with(consulta()))
                .andExpect(jsonPath("$.itens", hasSize(4)))
                .andExpect(jsonPath("$.itens[0].percentualSobreOriginal").value(20.00))
                .andExpect(jsonPath("$.acrescimos").value(35000.10))
                .andExpect(jsonPath("$.supressoes").value(5000))
                .andExpect(jsonPath("$.reajustes").value(6750.03))
                .andExpect(jsonPath("$.percentualAcrescimos").value(28.00))
                .andExpect(jsonPath("$.acimaDoLimite").value(true))
                .andExpect(jsonPath("$.valorAtual").value(161750.63))
                .andExpect(jsonPath("$.dataFinalAtual").value("2027-12-31"));

        // supressão que deixaria o valor negativo é recusada
        mvc.perform(put("/api/v1/aditivos/" + a2).with(operador()).contentType(MediaType.APPLICATION_JSON).content("""
                        {"especie":"ADITIVO","nome":"2º Termo Aditivo","tipoAditivoId":%d,"valor":-999999}
                        """.formatted(prorrogacao)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("As supressões não podem deixar o valor do contrato negativo."));

        // excluir só Gestor/Administrador; ao excluir a prorrogação, a vigência volta
        mvc.perform(delete("/api/v1/aditivos/" + a1).with(operador())).andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/aditivos/" + a1).with(gestor())).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/contratos/" + id).with(consulta()))
                .andExpect(jsonPath("$.dataFinalAtual").value("2026-12-31"))
                .andExpect(jsonPath("$.valorAtual").value(136750.53));

        // contrato encerrado não recebe aditivo; consulta não inclui
        mvc.perform(post("/api/v1/contratos/" + id + "/aditivos").with(consulta())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/v1/contratos/" + id).with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content(contrato(ug, 2001, f, LocalDate.of(2026, 1, 1), 12, "MESES", "")
                                .replace("EM_EXECUCAO", "ENCERRADO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valorAtual").value(136750.53));
        mvc.perform(post("/api/v1/contratos/" + id + "/aditivos").with(operador())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"especie":"ADITIVO","nome":"4º","tipoAditivoId":%d,"valor":0}
                                """.formatted(prorrogacao)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Contrato encerrado ou rescindido não recebe aditivo nem reajuste."));
    }
}
