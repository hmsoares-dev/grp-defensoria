package br.gov.sp.defensoria.grp;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Módulo Despesa sem contrato: cadastro, pesquisa, execução financeira (sem teto) e anexos. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ClassificacaoApiIT.Banco.class)
class DespesaSemContratoApiIT {

    @Autowired
    MockMvc mvc;

    static RequestPostProcessor operador() {
        return jwt().jwt(j -> j.subject("operador.despesa")).authorities(new SimpleGrantedAuthority("ROLE_OPERADOR"));
    }

    static RequestPostProcessor gestor() {
        return jwt().jwt(j -> j.subject("gestor.despesa")).authorities(new SimpleGrantedAuthority("ROLE_GESTOR"));
    }

    static RequestPostProcessor administrador() {
        return jwt().jwt(j -> j.subject("admin.despesa")).authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR"));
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

    @Test
    void cadastroPesquisaExecucaoEAnexos() throws Exception {
        int ano = 2034;
        long ug = idUg("420101");
        long fonte = buscar("/api/v1/fontes-recurso", "", "codigo", "001.001.001");
        mvc.perform(post("/api/v1/loas").with(gestor()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"exercicio\":%d}".formatted(ano))).andExpect(status().isCreated());
        long programa = criar("/api/v1/classificacoes-despesa", administrador(), "{\"tipo\":\"PROGRAMA\",\"codigo\":\"4820\",\"descricao\":\"Programa D\"}");
        long acao = criar("/api/v1/classificacoes-despesa", administrador(), "{\"tipo\":\"ACAO\",\"codigo\":\"5820\",\"descricao\":\"Ação D\"}");
        long dotacao = criar("/api/v1/loas/" + ano + "/dotacoes", gestor(), """
                {"unidadeGestoraId":%d,"funcaoId":%d,"subfuncaoId":%d,"programaId":%d,"acaoId":%d,
                 "naturezaId":%d,"fonteId":%d,"valor":2000}
                """.formatted(ug, buscar("/api/v1/classificacoes-despesa", "FUNCAO", "codigo", "04"),
                buscar("/api/v1/classificacoes-despesa", "SUBFUNCAO", "codigo", "122"), programa, acao,
                buscar("/api/v1/classificacoes-despesa", "NATUREZA", "codigo", "3.3.90.30"), fonte));

        long f1 = criar("/api/v1/fornecedores", operador(),
                "{\"tipoPessoa\":\"JURIDICA\",\"documento\":\"45197321000166\",\"nome\":\"Água Mineral Ltda\"}");
        long f2 = criar("/api/v1/fornecedores", operador(),
                "{\"tipoPessoa\":\"JURIDICA\",\"documento\":\"77314528000160\",\"nome\":\"Outra Empresa Ltda\"}");
        long classificacao = buscar("/api/v1/apoio-contratos", "CLASSIFICACAO", "descricao", "Materiais de consumo em geral");

        String despesa = """
                {"unidadeGestoraId":%d,"processoAdministrativo":"0000002662/2034","situacao":"%s",
                 "objeto":"Fornecimento de água mineral","classificacaoId":%d,"fornecedorIds":[%s]}
                """;
        long d = criar("/api/v1/despesas-sem-contrato", operador(), despesa.formatted(ug, "EM_EXECUCAO", classificacao, f1 + "," + f2));

        mvc.perform(get("/api/v1/despesas-sem-contrato").param("processo", "2662/2034").param("situacao", "EM_EXECUCAO")
                        .with(consulta()))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].classificacao.descricao").value("Materiais de consumo em geral"))
                .andExpect(jsonPath("$[0].fornecedores", hasSize(2)))
                .andExpect(jsonPath("$[0].empenhado").value(0));
        mvc.perform(get("/api/v1/despesas-sem-contrato").param("fornecedor", "água mineral").with(consulta()))
                .andExpect(jsonPath("$[*].id", hasItem((int) d)));

        // Sem teto de contrato (não há "saldo a empenhar"); o limite é o saldo da dotação
        String empenho = """
                {"unidadeGestoraId":%d,"ano":2034,"numero":"%s","dataEmissao":"2034-01-10","dotacaoId":%d,
                 "fornecedorId":%d,"meses":{"1":800,"2":700}}
                """;
        long e = criar("/api/v1/despesas-sem-contrato/" + d + "/empenhos", operador(), empenho.formatted(ug, "901", dotacao, f1));
        mvc.perform(get("/api/v1/despesas-sem-contrato/" + d + "/execucao").with(consulta()))
                .andExpect(jsonPath("$.resumo.valorAtual").value(nullValue()))
                .andExpect(jsonPath("$.resumo.saldoAEmpenhar").value(nullValue()))
                .andExpect(jsonPath("$.resumo.empenhado").value(1500))
                .andExpect(jsonPath("$.empenhos[0].numeroFormatado").value("2034NE901"))
                .andExpect(jsonPath("$.empenhos[0].dotacaoExcedida").value(false));
        mvc.perform(post("/api/v1/despesas-sem-contrato/" + d + "/empenhos").with(operador())
                        .contentType(MediaType.APPLICATION_JSON).content(empenho.formatted(ug, "903", dotacao, f1)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.startsWith(
                        "A dotação 04.122.4820.5820 · 3.3.90.30 tem saldo disponível de R$")));
        mvc.perform(get("/api/v1/despesas-sem-contrato/" + d).with(consulta()))
                .andExpect(jsonPath("$.empenhado").value(1500));

        // liquidação e demais passos usam as mesmas rotas dos contratos
        criar("/api/v1/empenhos/" + e + "/notas-lancamento", operador(),
                "{\"ano\":2034,\"numero\":\"901\",\"data\":\"2034-02-05\",\"mesReferencia\":1,\"valor\":800}");
        mvc.perform(get("/api/v1/despesas-sem-contrato/" + d + "/execucao").with(consulta()))
                .andExpect(jsonPath("$.notas", hasSize(1)))
                .andExpect(jsonPath("$.resumo.liquidado").value(800));

        // fornecedor de empenho precisa ser da despesa; quem tem empenho não sai da lista
        mvc.perform(put("/api/v1/despesas-sem-contrato/" + d).with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content(despesa.formatted(ug, "EM_EXECUCAO", classificacao, String.valueOf(f2))))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("O fornecedor Água Mineral Ltda tem empenho nesta despesa e não pode sair da lista."));

        // encerrada não recebe empenho
        mvc.perform(put("/api/v1/despesas-sem-contrato/" + d).with(operador()).contentType(MediaType.APPLICATION_JSON)
                        .content(despesa.formatted(ug, "ENCERRADA", classificacao, f1 + "," + f2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situacao").value("ENCERRADA"));
        mvc.perform(post("/api/v1/despesas-sem-contrato/" + d + "/empenhos").with(operador())
                        .contentType(MediaType.APPLICATION_JSON).content(empenho.formatted(ug, "902", dotacao, f1)))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Despesa encerrada não recebe empenho."));

        // Consulta não cadastra
        mvc.perform(post("/api/v1/despesas-sem-contrato").with(consulta()).contentType(MediaType.APPLICATION_JSON)
                        .content(despesa.formatted(ug, "EM_EXECUCAO", classificacao, String.valueOf(f1))))
                .andExpect(status().isForbidden());

        // anexos
        long tipo = buscar("/api/v1/apoio-contratos", "TIPO_ANEXO", "descricao", "Contrato assinado");
        var arquivo = new MockMultipartFile("arquivo", "nota.pdf", "application/pdf", "%PDF-1.4 nota".getBytes());
        mvc.perform(multipart("/api/v1/despesas-sem-contrato/" + d + "/anexos").file(arquivo)
                        .param("titulo", "Nota fiscal").param("tipoAnexoId", String.valueOf(tipo)).with(operador()))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/v1/despesas-sem-contrato/" + d + "/anexos").with(consulta()))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].titulo").value("Nota fiscal"));
    }
}
