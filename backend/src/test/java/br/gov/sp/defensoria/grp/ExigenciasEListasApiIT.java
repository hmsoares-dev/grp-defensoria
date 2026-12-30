package br.gov.sp.defensoria.grp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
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

/** Listas do sistema com início e fim (documentos de pagamento e listas do TCE-SP) e tamanho máximo dos arquivos. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ClassificacaoApiIT.Banco.class)
class ExigenciasEListasApiIT {

    private static final String PAGAMENTO = "/api/v1/listas-sistema/DOCUMENTO_PAGAMENTO/itens";
    private static final String SITUACAO = "/api/v1/listas-sistema/AUDESP_SITUACAO_OBRA/itens";

    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcTemplate jdbc;

    /** As outras classes usam o mesmo banco e contam com as listas iniciais. */
    @AfterEach
    void voltarAoInicio() {
        jdbc.update("DELETE FROM comum.item_lista WHERE criado_por <> 'migracao'");
        jdbc.update("UPDATE comum.item_lista SET fim = NULL, motivo_fim = NULL");
    }

    private static RequestPostProcessor papel(String papel) {
        return jwt().jwt(j -> j.subject("listas." + papel.toLowerCase())).authorities(new SimpleGrantedAuthority("ROLE_" + papel));
    }

    private ResultActions enviar(MockHttpServletRequestBuilder r, String papel, String corpo) throws Exception {
        return mvc.perform(r.contentType(MediaType.APPLICATION_JSON).content(corpo).with(papel(papel)));
    }

    private void recusa(MockHttpServletRequestBuilder r, String corpo, String mensagem) throws Exception {
        enviar(r, "ADMINISTRADOR", corpo).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail", containsString(mensagem)));
    }

    private long criar(String url, String corpo) throws Exception {
        String json = enviar(post(url), "ADMINISTRADOR", corpo).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.id")).longValue();
    }

    private long buscar(String url, String tipo, String campo, String valor) throws Exception {
        String json = mvc.perform(get(url).param("tipo", tipo).with(papel("ADMINISTRADOR"))).andReturn().getResponse().getContentAsString();
        List<Integer> ids = JsonPath.read(json, "$[?(@." + campo + " == '" + valor + "')].id");
        return ids.getFirst();
    }

    private static String item(String codigo, String nome, LocalDate inicio) {
        return "{\"codigo\":%s,\"descricao\":\"%s\",\"inicio\":\"%s\",\"motivo\":\"Norma nova\"}"
                .formatted(codigo == null ? "null" : "\"" + codigo + "\"", nome, inicio);
    }

    private static String fim(LocalDate data) {
        return "{\"aPartirDe\":\"%s\",\"motivo\":\"Saiu de uso\"}".formatted(data);
    }

    private long contrato(int numero, String cnpj) throws Exception {
        long f = criar("/api/v1/fornecedores",
                "{\"tipoPessoa\":\"JURIDICA\",\"documento\":\"%s\",\"nome\":\"Fornecedor Listas %d\"}".formatted(cnpj, numero));
        return criar("/api/v1/contratos", """
                {"unidadeGestoraId":%d,"numero":%d,"ano":2026,"processoAdministrativo":"2026/009%d","situacao":"EM_EXECUCAO",
                 "objeto":"Reforma","formaContratacao":"LICITACAO","modalidadeId":%d,"valorOriginal":50000,"reforma":true,
                 "dataInicioVigencia":"2026-01-01","prazoVigencia":12,"unidadePrazo":"MESES","fornecedorIds":[%d]}
                """.formatted(buscar("/api/v1/unidades-gestoras", "", "codigo", "420101"), numero, numero,
                buscar("/api/v1/apoio-contratos", "MODALIDADE", "descricao", "Pregão Eletrônico"), f));
    }

    @Test
    void listaGuardaInicioFimEHistorico() throws Exception {
        LocalDate hoje = LocalDate.now();
        enviar(get("/api/v1/listas-sistema"), "CONSULTA", "").andExpect(status().isOk())
                .andExpect(jsonPath("$.podeAlterar").value(false)).andExpect(jsonPath("$.listas", hasSize(23)))
                .andExpect(jsonPath("$.listas[?(@.codigo == 'DOCUMENTO_PAGAMENTO')].itens[*]", hasSize(3)));
        for (String papel : List.of("GESTOR", "OPERADOR", "CONSULTA")) {
            enviar(post(PAGAMENTO), papel, item(null, "Recibo", hoje)).andExpect(status().isForbidden());
        }
        recusa(post(PAGAMENTO), item(null, "Recibo", hoje.minusDays(1)), "a partir de hoje");
        recusa(post(PAGAMENTO), item(null, "fatura", hoje), "Já existe um item com esse nome");
        enviar(post(PAGAMENTO), "ADMINISTRADOR", item(null, "Nota de débito", hoje)).andExpect(status().isCreated());

        // Muda o nome amanhã: o de hoje fica com fim, e a mudança marcada pode ser cancelada
        String fatura = PAGAMENTO + "/FATURA";
        enviar(post(fatura + "/periodos"), "ADMINISTRADOR", item(null, "Fatura de serviço", hoje.plusDays(1)))
                .andExpect(status().isCreated());
        String periodos = "$.listas[?(@.codigo == 'DOCUMENTO_PAGAMENTO')].itens[?(@.codigo == 'FATURA')].periodos[*].fim";
        String json = enviar(get("/api/v1/listas-sistema"), "ADMINISTRADOR", "").andExpect(jsonPath("$.podeAlterar").value(true))
                .andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(json, periodos)).containsExactly(null, hoje.toString());
        recusa(post(fatura + "/fim"), fim(hoje.plusDays(5)), "já tem uma mudança marcada");
        enviar(delete(fatura + "/marcada"), "ADMINISTRADOR", "").andExpect(status().isNoContent());
        json = enviar(get("/api/v1/listas-sistema"), "ADMINISTRADOR", "").andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(json, periodos)).containsExactly((String) null);
        recusa(delete(fatura + "/marcada"), "", "Não há mudança marcada");

        // Encerrado sai da escolha e pode voltar; a lista não fica vazia
        enviar(post(fatura + "/fim"), "ADMINISTRADOR", fim(hoje)).andExpect(status().isOk())
                .andExpect(jsonPath("$.fim").value(hoje.minusDays(1).toString()));
        recusa(post(fatura + "/fim"), fim(hoje), "já saiu da lista");
        enviar(post(PAGAMENTO + "/NOTA_FISCAL/fim"), "ADMINISTRADOR", fim(hoje)).andExpect(status().isOk());
        enviar(post(PAGAMENTO + "/OUTROS/fim"), "ADMINISTRADOR", fim(hoje)).andExpect(status().isOk());
        recusa(post(PAGAMENTO + "/NOTA_DE_DEBITO/fim"), fim(hoje.plusDays(1)), "ao menos um item em uso");
        enviar(post(fatura + "/periodos"), "ADMINISTRADOR", item(null, "Fatura", hoje)).andExpect(status().isCreated());

        // Códigos do TCE-SP: número, sem repetir e na faixa que o GRP entende
        recusa(post(SITUACAO), item("55", "Nova", hoje), "10 a 49 ou de 90 a 99");
        recusa(post(SITUACAO), item("39", "Nova", hoje), "já existe nesta lista");
    }

    @Test
    void tipoDeDocumentoNovoValeNoAteste() throws Exception {
        LocalDate hoje = LocalDate.now();
        long contrato = contrato(9401, "90461011000161");
        String url = "/api/v1/contratos/" + contrato + "/atestes";
        String fatura = """
                {"competencia":"%s","tipoDocumento":"%s","numeroDocumento":"%s","dataEmissao":"%s",
                 "valorDocumento":100,"glosaAdicional":0,"pelaDirecao":true,"dataAteste":"%s","resultados":[],"descontosMulta":[]}
                """;
        String mes = hoje.withDayOfMonth(1).toString();
        recusa(post(url), fatura.formatted(mes, "NOTA_DE_DEBITO", "ND 1", hoje, hoje), "tipo de documento");
        enviar(post(PAGAMENTO), "ADMINISTRADOR", item(null, "Nota de débito", hoje)).andExpect(status().isCreated());
        criar(url, fatura.formatted(mes, "NOTA_DE_DEBITO", "ND 1", hoje, hoje));

        // Saiu da lista: documento de hoje não aceita; o emitido quando ainda valia aceita
        enviar(post(PAGAMENTO + "/FATURA/fim"), "ADMINISTRADOR", fim(hoje)).andExpect(status().isOk());
        recusa(post(url), fatura.formatted(mes, "FATURA", "F 1", hoje, hoje), "tipo de documento");
        criar(url, fatura.formatted(mes, "FATURA", "F 2", hoje.minusDays(1), hoje));
    }

    @Test
    void codigoNovoDoTceValeNaObra() throws Exception {
        LocalDate hoje = LocalDate.now();
        long obra = criar("/api/v1/obras", """
                {"contratoId":%d,"nome":"Reforma","categoria":9,"tipoObraServico":212,"regimeExecucao":1,
                 "enderecos":[{"municipioAudesp":1,"descricao":"Rua Boa Vista, 200","latitude":-23.54,"longitude":-46.63}]}
                """.formatted(contrato(9402, "90461012000106")));
        String url = "/api/v1/obras/" + obra + "/situacoes";
        String situacao = "{\"codigo\":15,\"dataSituacao\":\"%s\"}".formatted(hoje);
        recusa(post(url), situacao, "Situação da obra inválida: 15.");
        enviar(post(SITUACAO), "ADMINISTRADOR", item("15", "Em execução com ressalva", hoje)).andExpect(status().isCreated());
        criar(url, situacao);

        // O nome gravado continua o do dia, mesmo quando a lista muda
        enviar(post(SITUACAO + "/15/periodos"), "ADMINISTRADOR", item(null, "Outro nome", hoje.plusDays(1))).andExpect(status().isCreated());
        enviar(get(url), "CONSULTA", "").andExpect(status().isOk())
                .andExpect(jsonPath("$[0].descricao").value("Em execução com ressalva"));
    }

    @Test
    void tamanhoMaximoDoArquivoSegueARegra() throws Exception {
        long contrato = contrato(9403, "90461013000150");
        byte[] doisMega = Arrays.copyOf("%PDF-1.4 teste".getBytes(), 2 * 1024 * 1024);
        long tipo = buscar("/api/v1/apoio-contratos", "TIPO_ANEXO", "descricao", "Contrato assinado");
        var envio = multipart("/api/v1/contratos/" + contrato + "/anexos")
                .file(new MockMultipartFile("arquivo", "contrato.pdf", "application/pdf", doisMega))
                .param("titulo", "Contrato").param("tipoAnexoId", String.valueOf(tipo)).with(papel("OPERADOR"));
        RegraDeTeste.com(jdbc, "ARQUIVO_CONTRATOS", "1", () -> mvc.perform(envio).andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("O arquivo passa de 1 MB.")));
        mvc.perform(envio).andExpect(status().isCreated());
        recusa(post("/api/v1/regras-sistema/ARQUIVO_CONTRATOS/vigencias"),
                "{\"valor\":\"61\",\"inicio\":\"%s\",\"motivo\":\"Teste\"}".formatted(LocalDate.now()), "60");
    }
}
