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
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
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

/**
 * Módulo de Imóveis e Unidades: cadastro do imóvel com características das Tabelas, contratos ligados (com rateio
 * e reajuste), contas de consumo e faturas, gastos de implantação, vistorias, AVCB e o custo da Unidade.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ClassificacaoApiIT.Banco.class)
class ImoveisApiIT {

    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void ordemDaDespesaSemExigencia() {
        OrdemDaDespesaSemExigencia.ligar(jdbc);
    }

    @AfterEach
    void voltarAOrdemDaDespesa() {
        OrdemDaDespesaSemExigencia.desligar(jdbc);
    }

    static RequestPostProcessor operador() {
        return jwt().jwt(j -> j.subject("operador.imoveis")).authorities(new SimpleGrantedAuthority("ROLE_OPERADOR"));
    }

    static RequestPostProcessor gestor() {
        return jwt().jwt(j -> j.subject("gestor.imoveis")).authorities(new SimpleGrantedAuthority("ROLE_GESTOR"));
    }

    static RequestPostProcessor administrador() {
        return jwt().jwt(j -> j.subject("admin.imoveis")).authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR"));
    }

    static RequestPostProcessor consulta() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_CONSULTA"));
    }

    private ResultActions enviar(MockHttpServletRequestBuilder r, RequestPostProcessor quem, String corpo) throws Exception {
        return mvc.perform(r.with(quem).contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    private long criar(String url, RequestPostProcessor quem, String corpo) throws Exception {
        String json = enviar(post(url), quem, corpo).andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString();
        return ((Number) JsonPath.read(json, "$.id")).longValue();
    }

    private void recusa(MockHttpServletRequestBuilder r, String corpo, String mensagem) throws Exception {
        enviar(r, operador(), corpo).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(mensagem));
    }

    private long buscar(String url, String tipo, String campo, String valor) throws Exception {
        String json = mvc.perform(get(url).param("tipo", tipo).with(consulta())).andReturn().getResponse().getContentAsString();
        List<Integer> ids = JsonPath.read(json, "$[?(@." + campo + " == '" + valor + "')].id");
        return ids.getFirst();
    }

    private long apoio(String tipo, String descricao) throws Exception {
        String json = mvc.perform(get("/api/v1/apoio-imoveis/" + tipo).with(consulta())).andReturn().getResponse()
                .getContentAsString();
        List<Integer> ids = JsonPath.read(json, "$[?(@.descricao == '" + descricao + "')].id");
        return ids.getFirst();
    }

    private long idUg(String codigo) throws Exception {
        String json = mvc.perform(get("/api/v1/unidades-gestoras").with(consulta())).andReturn().getResponse().getContentAsString();
        List<Integer> ids = JsonPath.read(json, "$[?(@.codigo == '" + codigo + "')].id");
        return ids.getFirst();
    }

    /** Contrato de locação com um pagamento de R$ 4.000,00 em fevereiro de 2039. */
    private long contratoComPagamento() throws Exception {
        int ano = 2039;
        long ug = idUg("420101");
        long fonte = buscar("/api/v1/fontes-recurso", "", "codigo", "1.500.10");
        enviar(post("/api/v1/loas"), gestor(), "{\"exercicio\":%d}".formatted(ano)).andExpect(status().isCreated());
        long programa = criar("/api/v1/classificacoes-despesa", administrador(),
                "{\"tipo\":\"PROGRAMA\",\"codigo\":\"4870\",\"descricao\":\"Programa I\"}");
        long acao = criar("/api/v1/classificacoes-despesa", administrador(),
                "{\"tipo\":\"ACAO\",\"codigo\":\"5870\",\"descricao\":\"Ação I\"}");
        long natureza = buscar("/api/v1/classificacoes-despesa", "NATUREZA", "codigo", "4.4.90.51");
        long dotacao = criar("/api/v1/loas/" + ano + "/dotacoes", gestor(), """
                {"unidadeGestoraId":%d,"funcaoId":%d,"subfuncaoId":%d,"programaId":%d,"acaoId":%d,
                 "naturezaId":%d,"fonteId":%d,"valor":900000}
                """.formatted(ug, buscar("/api/v1/classificacoes-despesa", "FUNCAO", "codigo", "04"),
                buscar("/api/v1/classificacoes-despesa", "SUBFUNCAO", "codigo", "122"), programa, acao, natureza, fonte));
        long f = criar("/api/v1/fornecedores", operador(),
                "{\"tipoPessoa\":\"JURIDICA\",\"documento\":\"55.667.788/0001-86\",\"nome\":\"Imobiliária Paulista Ltda\"}");
        long modalidade = buscar("/api/v1/apoio-contratos", "MODALIDADE", "descricao", "Pregão Eletrônico");
        long igpm = buscar("/api/v1/apoio-contratos", "INDICE_REAJUSTE", "descricao", "IGP-M/FGV");
        long contrato = criar("/api/v1/contratos", operador(), """
                {"unidadeGestoraId":%d,"numero":3901,"ano":2026,"processoAdministrativo":"2026/0003901","situacao":"EM_EXECUCAO",
                 "objeto":"Locação do imóvel da Unidade Campinas","formaContratacao":"LICITACAO","modalidadeId":%d,
                 "naturezaDespesaId":%d,"valorOriginal":120000,"dataAssinatura":"2025-01-02",
                 "dataInicioVigencia":"2025-01-02","prazoVigencia":60,"unidadePrazo":"MESES","comReajuste":true,
                 "indiceReajusteId":%d,"mesReajuste":1,"fornecedorIds":[%d]}
                """.formatted(ug, modalidade, natureza, igpm, f));
        long empenho = criar("/api/v1/contratos/" + contrato + "/empenhos", operador(), """
                {"unidadeGestoraId":%d,"ano":%d,"numero":"%dNE03901","dataEmissao":"%d-01-10","dotacaoId":%d,
                 "fornecedorId":%d,"meses":{"1":10000}}
                """.formatted(ug, ano, ano, ano, dotacao, f));
        long nl = criar("/api/v1/empenhos/" + empenho + "/notas-lancamento", operador(),
                "{\"ano\":%d,\"numero\":\"39\",\"data\":\"%d-02-05\",\"mesReferencia\":1,\"valor\":4000}".formatted(ano, ano));
        long pd = criar("/api/v1/notas-lancamento/" + nl + "/programacoes-desembolso", operador(),
                "{\"ano\":%d,\"numero\":\"39\",\"data\":\"%d-02-06\",\"valor\":4000}".formatted(ano, ano));
        long ateste = criar("/api/v1/contratos/" + contrato + "/atestes", administrador(), """
                {"competencia":"2026-01-01","tipoDocumento":"FATURA","numeroDocumento":"ALUGUEL 02","valorDocumento":4000,
                 "pelaDirecao":true,"dataAteste":"2026-02-05","resultados":[],"descontosMulta":[]}
                """);
        enviar(post("/api/v1/atestes/" + ateste + "/atestado"), administrador(), "").andExpect(status().isOk());
        criar("/api/v1/programacoes-desembolso/" + pd + "/pagamentos", operador(), """
                {"atesteId":%d,"tipoDocumento":"FATURA","numeroDocumento":"ALUGUEL 02","dataPagamento":"%d-02-10",
                 "valorDocumento":4000,"desconto":0}
                """.formatted(ateste, ano));
        return contrato;
    }

    private long tipoImovel(String codigo) throws Exception {
        String json = mvc.perform(get("/api/v1/apoio-imoveis/TIPO_IMOVEL").with(consulta())).andReturn().getResponse()
                .getContentAsString();
        List<Integer> ids = JsonPath.read(json, "$[?(@.codigo == '" + codigo + "')].id");
        return ids.getFirst();
    }

    private long regional(String nome) throws Exception {
        return criar("/api/v1/unidades", gestor(), """
                {"regional":true,"nome":"%s","inicio":"2020-01-01","motivo":"Teste"}""".formatted(nome));
    }

    private String imovelJson(String nome, String ocupacao, long regional, String extra) throws Exception {
        return imovelJson(nome, tipoImovel(ocupacao), regional, extra);
    }

    private String imovelJson(String nome, long tipoImovel, long regional, String extra) {
        return """
                {"nome":"%s","sigla":"UCAMP","regionalId":%d,"tipoImovelId":%d,"ativo":true,"cep":"13010111",
                 "logradouro":"Rua Bernardino de Campos","numero":"1000","bairro":"Centro","municipio":"Campinas",
                 "areaTerreno":1200.5,"areaConstruida":800,"pisos":3,"elevadores":1,"vagasServidores":20,
                 "vagasVisitantes":5,"vagasPcd":2,"acessosEntrada":2%s}
                """.formatted(nome, regional, tipoImovel, extra);
    }

    @Test
    void tabelasDoModuloSoAdministradorAltera() throws Exception {
        String s = UUID.randomUUID().toString().substring(0, 6);
        mvc.perform(get("/api/v1/apoio-imoveis/TIPO_DOCUMENTO").with(consulta())).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.codigo == 'AVCB')]").exists());
        enviar(post("/api/v1/apoio-imoveis/CARACTERISTICA"), gestor(), "{\"descricao\":\"Poço\",\"tipoResposta\":\"SIM_NAO\"}")
                .andExpect(status().isForbidden());
        long regional = regional("Regional " + s);
        enviar(post("/api/v1/apoio-imoveis/CARACTERISTICA"), administrador(), "{\"descricao\":\"Poço artesiano " + s + "\"}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Informe o tipo de resposta."));
        long poco = criar("/api/v1/apoio-imoveis/CARACTERISTICA", administrador(),
                "{\"descricao\":\"Poço artesiano " + s + "\",\"tipoResposta\":\"SIM_NAO\"}");
        // item do sistema não sai; item em uso não é excluído
        long locacao = apoio("TIPO_CONTRATO", "Locação do imóvel");
        mvc.perform(delete("/api/v1/apoio-imoveis/TIPO_CONTRATO/" + locacao).with(administrador()))
                .andExpect(status().isUnprocessableContent());
        criar("/api/v1/imoveis", operador(), imovelJson("Unidade Tabelas " + s, "PROPRIO", regional,
                ",\"caracteristicas\":{\"%d\":\"sim\"}".formatted(poco)));
        mvc.perform(delete("/api/v1/apoio-imoveis/CARACTERISTICA/" + poco).with(administrador()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("“Poço artesiano " + s + "” está em uso em 1 cadastro. Desative em vez de excluir."));

        // tipos de imóvel: os três do sistema e novos, cada um funcionando como próprio, cedido ou alugado
        mvc.perform(get("/api/v1/apoio-imoveis/TIPO_IMOVEL").with(consulta())).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.codigo == 'ALUGADO')].natureza").value("ALUGADO"));
        enviar(post("/api/v1/apoio-imoveis/TIPO_IMOVEL"), administrador(), "{\"descricao\":\"Comodato " + s + "\"}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Informe como o tipo funciona (próprio, cedido ou alugado)."));
        long comodato = criar("/api/v1/apoio-imoveis/TIPO_IMOVEL", administrador(),
                "{\"descricao\":\"Comodato " + s + "\",\"natureza\":\"CEDIDO\"}");
        long proprio = tipoImovel("PROPRIO");
        enviar(put("/api/v1/apoio-imoveis/TIPO_IMOVEL/" + proprio), administrador(),
                "{\"descricao\":\"Próprio\",\"natureza\":\"ALUGADO\"}")
                .andExpect(status().isUnprocessableContent());
        long cedido = criar("/api/v1/imoveis", operador(), imovelJson("Unidade Comodato " + s, comodato, regional,
                ",\"proprietario\":\"Prefeitura\",\"instrumentoCessao\":\"Termo 1/2026\""));
        mvc.perform(get("/api/v1/imoveis/" + cedido).with(consulta())).andExpect(status().isOk())
                .andExpect(jsonPath("$.tipoImovel").value("Comodato " + s))
                .andExpect(jsonPath("$.ocupacao").value("CEDIDO"))
                .andExpect(jsonPath("$.instrumentoCessao").value("Termo 1/2026"));
        mvc.perform(delete("/api/v1/apoio-imoveis/TIPO_IMOVEL/" + comodato).with(administrador()))
                .andExpect(status().isUnprocessableContent());
    }

    private List<String> avisosDe(long imovel) throws Exception {
        return JsonPath.read(mvc.perform(get("/api/v1/imoveis/" + imovel + "/custo").with(consulta())).andReturn()
                .getResponse().getContentAsString(), "$.avisos[*].mensagem");
    }

    @Test
    void cadastroContratosContasGastosAvisosECusto() throws Exception {
        String s = UUID.randomUUID().toString().substring(0, 6);
        long regional = regional("Regional Campinas " + s);
        long salas = apoio("CARACTERISTICA", "Salas de atendimento");
        long gerador = apoio("CARACTERISTICA", "Gerador de energia");

        // validações e características
        recusa(post("/api/v1/imoveis"), imovelJson("Unidade Campinas " + s, "ALUGADO", regional, "")
                .replace("13010111", "1301"), "CEP inválido: use 00000-000.");
        recusa(post("/api/v1/imoveis"), imovelJson("Unidade Campinas " + s, "ALUGADO", regional,
                ",\"caracteristicas\":{\"%d\":\"muitas\"}".formatted(salas)), "Informe um número em Salas de atendimento.");
        enviar(post("/api/v1/imoveis"), consulta(), imovelJson("X " + s, "PROPRIO", regional, "")).andExpect(status().isForbidden());
        long imovel = criar("/api/v1/imoveis", operador(), imovelJson("Unidade Campinas " + s, "ALUGADO", regional,
                ",\"proprietario\":\"Imobiliária Paulista\",\"caracteristicas\":{\"%d\":\"12\",\"%d\":\"Não\"}"
                        .formatted(salas, gerador)));
        mvc.perform(get("/api/v1/imoveis/" + imovel).with(consulta())).andExpect(status().isOk())
                .andExpect(jsonPath("$.cep").value("13010-111"))
                .andExpect(jsonPath("$.uf").value("SP"))
                .andExpect(jsonPath("$.regional").value("Regional Campinas " + s))
                .andExpect(jsonPath("$.caracteristicas['" + salas + "']").value("12"))
                .andExpect(jsonPath("$.caracteristicas['" + gerador + "']").value("NAO"));
        recusa(post("/api/v1/imoveis"), imovelJson("unidade campinas " + s, "PROPRIO", regional, ""),
                "Já existe o imóvel “Unidade Campinas " + s + "”.");
        long outro = criar("/api/v1/imoveis", operador(), imovelJson("Unidade Valinhos " + s, "PROPRIO", regional, ""));

        // alugado sem contrato de locação gera aviso
        mvc.perform(get("/api/v1/imoveis/" + imovel + "/custo").with(consulta()))
                .andExpect(jsonPath("$.avisos[?(@.mensagem == 'Imóvel alugado sem contrato de locação ligado')]").exists())
                .andExpect(jsonPath("$.avisos[?(@.mensagem == 'Sem AVCB ou CLCB cadastrado')]").exists());

        // contrato de locação: rateio entre imóveis até 100%
        long contrato = contratoComPagamento();
        mvc.perform(get("/api/v1/imoveis/contratos-disponiveis").param("texto", "Unidade Campinas").with(consulta()))
                .andExpect(jsonPath("$[?(@.id == %d)].numeroAno".formatted(contrato)).value("3901/2026"));
        long locacao = apoio("TIPO_CONTRATO", "Locação do imóvel");
        long vinculo = criar("/api/v1/imoveis/" + imovel + "/contratos", operador(),
                "{\"contratoId\":%d,\"tipoContratoId\":%d,\"percentualRateio\":60}".formatted(contrato, locacao));
        recusa(post("/api/v1/imoveis/" + imovel + "/contratos"),
                "{\"contratoId\":%d,\"tipoContratoId\":%d}".formatted(contrato, locacao), "Este contrato já está ligado ao imóvel.");
        recusa(post("/api/v1/imoveis/" + outro + "/contratos"),
                "{\"contratoId\":%d,\"tipoContratoId\":%d,\"percentualRateio\":50}".formatted(contrato, locacao),
                "Este contrato já tem 60% em outros imóveis; a soma das partes não pode passar de 100%.");
        criar("/api/v1/imoveis/" + outro + "/contratos", operador(),
                "{\"contratoId\":%d,\"tipoContratoId\":%d,\"percentualRateio\":40}".formatted(contrato, locacao));
        mvc.perform(get("/api/v1/imoveis/" + imovel + "/contratos").with(consulta()))
                .andExpect(jsonPath("$[0].id").value(vinculo))
                .andExpect(jsonPath("$[0].locacao").value(true))
                .andExpect(jsonPath("$[0].contrato.numeroAno").value("3901/2026"))
                .andExpect(jsonPath("$[0].comReajuste").value(true))
                .andExpect(jsonPath("$[0].proximoReajuste").value("2026-01-02"));

        // conta de energia e faturas
        long energia = apoio("TIPO_SERVICO", "Energia elétrica");
        long conta = criar("/api/v1/imoveis/" + imovel + "/contas", operador(),
                "{\"tipoServicoId\":%d,\"fornecedor\":\"CPFL Paulista\",\"identificador\":\"4001234567\",\"diaVencimento\":15}"
                        .formatted(energia));
        String fatura = "{\"ano\":%d,\"mes\":%d,\"valor\":%s,\"consumo\":1830.5}";
        criar("/api/v1/imoveis/" + imovel + "/contas/" + conta + "/faturas", operador(), fatura.formatted(2026, 3, "512.40"));
        recusa(post("/api/v1/imoveis/" + imovel + "/contas/" + conta + "/faturas"), fatura.formatted(2026, 3, "1"),
                "Já há fatura desta conta em 03/2026. Altere a que já existe.");
        YearMonth futuro = YearMonth.now().plusMonths(1);
        recusa(post("/api/v1/imoveis/" + imovel + "/contas/" + conta + "/faturas"),
                fatura.formatted(futuro.getYear(), futuro.getMonthValue(), "1"), "A competência não pode ser futura.");
        mvc.perform(delete("/api/v1/imoveis/" + imovel + "/contas/" + conta).with(gestor()))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(get("/api/v1/imoveis/" + imovel + "/contas").with(consulta()))
                .andExpect(jsonPath("$[0].unidadeConsumo").value("kWh"))
                .andExpect(jsonPath("$[0].faturas[0].valor").value(512.40));

        // gastos de implantação; o contrato ligado não pode virar gasto (contaria duas vezes)
        long mobiliario = apoio("CATEGORIA_GASTO", "Mobiliário");
        String gasto = "{\"categoriaId\":%d,\"dataGasto\":\"2026-05-20\",\"descricao\":\"Cadeiras e mesas\",\"valor\":10000%s}";
        recusa(post("/api/v1/imoveis/" + imovel + "/gastos"), gasto.formatted(mobiliario, ",\"contratoId\":" + contrato),
                "Este contrato já está ligado ao imóvel (aba Contratos ou Obras) e os pagamentos dele já entram no custo "
                        + "da Unidade. Não lance o mesmo valor como gasto.");
        criar("/api/v1/imoveis/" + imovel + "/gastos", operador(), gasto.formatted(mobiliario, ""));

        // AVCB vencido e vistoria com pendências
        long avcb = apoio("TIPO_DOCUMENTO", "AVCB (Auto de Vistoria do Corpo de Bombeiros)");
        criar("/api/v1/imoveis/" + imovel + "/documentos", operador(),
                "{\"tipoDocumentoId\":%d,\"numero\":\"123456\",\"dataEmissao\":\"2021-01-10\",\"dataValidade\":\"2024-01-10\"}"
                        .formatted(avcb));
        recusa(post("/api/v1/imoveis/" + imovel + "/vistorias"),
                "{\"dataVistoria\":\"2026-06-01\",\"tipo\":\"PERIODICA\",\"responsavel\":\"Eng. Ana\",\"resultado\":\"COM_PENDENCIAS\"}",
                "Descreva as pendências encontradas.");
        criar("/api/v1/imoveis/" + imovel + "/vistorias", operador(), """
                {"dataVistoria":"2026-06-01","tipo":"PERIODICA","responsavel":"Eng. Ana","resultado":"COM_PENDENCIAS",
                 "pendencias":"Infiltração no 2º piso","proximaVistoria":"2026-07-01"}""");
        mvc.perform(get("/api/v1/imoveis/" + imovel + "/documentos").with(consulta()))
                .andExpect(jsonPath("$[0].situacao").value("VENCIDO"));

        String custo = mvc.perform(get("/api/v1/imoveis/" + imovel + "/custo").with(consulta()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.custo.anos[0].ano").value(2039))
                .andExpect(jsonPath("$.custo.anos[0].porGrupo.LOCACAO").value(2400.00))
                .andExpect(jsonPath("$.custo.anos[1].ano").value(2026))
                .andExpect(jsonPath("$.custo.anos[1].porGrupo.CONTAS").value(512.40))
                .andExpect(jsonPath("$.custo.anos[1].porGrupo.GASTOS").value(10000.00))
                .andExpect(jsonPath("$.custo.anos[1].investimento").value(10000.00))
                .andExpect(jsonPath("$.custo.totalCusteio").value(2912.40))
                .andExpect(jsonPath("$.custo.total").value(12912.40))
                .andExpect(jsonPath("$.avisos[?(@.mensagem == 'AVCB vencido em 10/01/2024')].gravidade").value("VENCIDO"))
                .andExpect(jsonPath("$.avisos[?(@.mensagem == 'Vistoria atrasada (prevista para 01/07/2026)')]").exists())
                .andExpect(jsonPath("$.avisos[?(@.mensagem == 'Imóvel alugado sem contrato de locação ligado')]").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        List<String> mensagens = JsonPath.read(custo, "$.avisos[*].mensagem");
        assertThat(mensagens).anyMatch(m -> m.startsWith("Reajuste anual do contrato 3901/2026"));

        // documento de uma terceira Unidade vence em 100 dias: só avisa quando a regra manda avisar antes
        long terceiro = criar("/api/v1/imoveis", operador(), imovelJson("Unidade Sumaré " + s, "PROPRIO", 
                regional("Regional Sumaré " + s), ""));
        LocalDate validade = LocalDate.now().plusDays(100);
        criar("/api/v1/imoveis/" + terceiro + "/documentos", operador(),
                "{\"tipoDocumentoId\":%d,\"numero\":\"9\",\"dataEmissao\":\"2024-01-10\",\"dataValidade\":\"%s\"}".formatted(avcb, validade));
        criar("/api/v1/imoveis/" + terceiro + "/vistorias", operador(), """
                {"dataVistoria":"2026-06-01","tipo":"PERIODICA","responsavel":"Eng. Ana","resultado":"SEM_PENDENCIAS",
                 "proximaVistoria":"%s"}""".formatted(LocalDate.now().plusDays(40)));
        assertThat(avisosDe(terceiro)).noneMatch(m -> m.startsWith("AVCB vence em") || m.startsWith("Vistoria prevista"));
        mvc.perform(get("/api/v1/imoveis/" + terceiro + "/documentos").with(consulta())).andExpect(jsonPath("$[0].situacao").value("VIGENTE"));
        RegraDeTeste.com(jdbc, "IMOVEL_AVISO_DOCUMENTO", "120", () -> {
            assertThat(avisosDe(terceiro)).anyMatch(m -> m.startsWith("AVCB vence em"));
            mvc.perform(get("/api/v1/imoveis/" + terceiro + "/documentos").with(consulta()))
                    .andExpect(jsonPath("$[0].situacao").value("VENCE_EM_BREVE"));
        });
        RegraDeTeste.com(jdbc, "IMOVEL_AVISO_VISTORIA", "45", () ->
                assertThat(avisosDe(terceiro)).anyMatch(m -> m.startsWith("Vistoria prevista")));

        // painel do ano 2039: 60% do aluguel nesta Unidade, 40% na outra
        mvc.perform(get("/api/v1/imoveis/painel").param("ano", "2039").param("regionalId", String.valueOf(regional))
                        .with(consulta()))
                .andExpect(jsonPath("$.unidades[?(@.imovelId == %d)].custeio".formatted(imovel)).value(2400.00))
                .andExpect(jsonPath("$.unidades[?(@.imovelId == %d)].custoM2".formatted(imovel)).value(3.00))
                .andExpect(jsonPath("$.unidades[?(@.imovelId == %d)].custeio".formatted(outro)).value(1600.00))
                .andExpect(jsonPath("$.unidades[?(@.imovelId == %d)].vencidos".formatted(imovel)).value(2));

        // excluir: só com acesso completo, e só imóvel sem histórico
        mvc.perform(delete("/api/v1/imoveis/" + imovel).with(operador())).andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/imoveis/" + imovel).with(gestor())).andExpect(status().isUnprocessableContent());
        mvc.perform(delete("/api/v1/imoveis/" + outro + "/contratos/"
                + JsonPath.<Integer>read(mvc.perform(get("/api/v1/imoveis/" + outro + "/contratos").with(consulta()))
                        .andReturn().getResponse().getContentAsString(), "$[0].id")).with(gestor()))
                .andExpect(status().isNoContent());
        mvc.perform(delete("/api/v1/imoveis/" + outro).with(gestor())).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/imoveis/obras-disponiveis").with(consulta())).andExpect(status().isOk());
    }
}
