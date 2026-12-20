package br.gov.sp.defensoria.grp;

import static br.gov.sp.defensoria.grp.ImportacaoLoaApiIT.administrador;
import static br.gov.sp.defensoria.grp.ImportacaoLoaApiIT.consulta;
import static br.gov.sp.defensoria.grp.ImportacaoLoaApiIT.gestor;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.gov.sp.defensoria.grp.orcamento.aplicacao.LeitorPlanilhaPropostaTest;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

/** Arquivos da POS/PLOA e importação dos valores pelo PDF (PLOA) e pela planilha (POS). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ClassificacaoApiIT.Banco.class)
class ImportacaoPropostaApiIT {

    @Autowired
    MockMvc mvc;

    @Test
    void importaAPloaDoPdfSemMexerNaPos() throws Exception {
        var pdf = new MockMultipartFile("arquivo", "PLOA.pdf", "application/pdf", ImportacaoLoaApiIT.pdfLoa());
        mvc.perform(multipart("/api/v1/importacao-propostas/ploa/leitura").file(pdf).with(gestor()))
                .andExpect(status().isForbidden());
        String previa = mvc.perform(multipart("/api/v1/importacao-propostas/ploa/leitura").file(pdf).with(administrador()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.origem").value("PDF"))
                .andExpect(jsonPath("$.etapa").value("PLOA"))
                .andExpect(jsonPath("$.linhas", hasSize(16)))
                .andExpect(jsonPath("$.totalLido").value(1860084465))
                .andReturn().getResponse().getContentAsString();
        int ug = JsonPath.read(previa, "$.unidadeGestoraSugeridaId");
        List<Integer> tesouro = JsonPath.read(previa, "$.fontes[?(@.codigoLoa == '1.500.10')].fonteSugeridaId");

        // a pessoa trocou a ação na conferência (6201 em vez de 6288 lida no PDF)
        String corpo = """
                {"exercicio":2042,"unidadeGestoraId":%d,"substituir":false,
                 "classificacoes":[
                   {"tipo":"FUNCAO","codigo":"03","descricao":"ESSENCIAL À JUSTIÇA"},
                   {"tipo":"SUBFUNCAO","codigo":"092","descricao":"REPRESENTAÇÃO JUDICIAL E EXTRAJUDICIAL"},
                   {"tipo":"PROGRAMA","codigo":"4200","descricao":"ASSISTÊNCIA JURÍDICA, INTEGRAL E GRATUITA"},
                   {"tipo":"ACAO","codigo":"6201","descricao":"AÇÃO CORRIGIDA NA CONFERÊNCIA"},
                   {"tipo":"NATUREZA","codigo":"3.1.00.00","descricao":"PESSOAL E ENCARGOS SOCIAIS"}],
                 "fontes":[{"codigoLoa":"1.500.10","fonteId":%d}],
                 "linhas":[
                   {"funcao":"03","subfuncao":"092","programa":"4200","acao":"6201","natureza":"3.1.00.00",
                    "fonteCodigo":"1.500.10","valor":150000000},
                   {"funcao":"03","subfuncao":"092","programa":"4200","acao":"6201","natureza":"3.1.00.00",
                    "fonteCodigo":"1.500.10","valor":91573}]}
                """.formatted(ug, tesouro.getFirst());
        mvc.perform(post("/api/v1/importacao-propostas/ploa").with(administrador())
                        .contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.etapa").value("PLOA"))
                .andExpect(jsonPath("$.dotacoesGravadas").value(1))
                .andExpect(jsonPath("$.total").value(150091573));

        mvc.perform(get("/api/v1/propostas-orcamentarias/2042").with(consulta()))
                .andExpect(jsonPath("$.linhas", hasSize(1)))
                .andExpect(jsonPath("$.linhas[0].ploa").value(150091573))
                .andExpect(jsonPath("$.linhas[0].pos").doesNotExist());
    }

    @Test
    void importaAPosDaPlanilhaESubstituiOQueNaoVeio() throws Exception {
        // POS já lançada pela tela numa dotação que não está na planilha: some com "substituir"
        String fonte = mvc.perform(get("/api/v1/fontes-recurso").with(consulta())).andReturn().getResponse()
                .getContentAsString();
        int tesouro = ((List<Integer>) JsonPath.read(fonte, "$[?(@.codigo == '001.001.001')].id")).getFirst();

        byte[] xlsx = LeitorPlanilhaPropostaTest.planilha(
                new Object[] {"UG", "Programa de trabalho", "Natureza", "Fonte", "Valor", "Descrição da ação"},
                new Object[] {"420031", "03.128.4243.5843", "3.3.90.39", "001.001.001", 120000, "AÇÃO DA PLANILHA"},
                new Object[] {"999999", "03.128.4243.5843", "3.3.90.30", "001.001.001", 30000, null});
        var arquivo = new MockMultipartFile("arquivo", "POS.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", xlsx);
        mvc.perform(multipart("/api/v1/importacao-propostas/ploa/leitura").file(arquivo).with(administrador()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Para a PLOA, envie o arquivo PDF."));
        String previa = mvc.perform(multipart("/api/v1/importacao-propostas/pos/leitura").file(arquivo).with(administrador()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.origem").value("PLANILHA"))
                .andExpect(jsonPath("$.linhas", hasSize(2)))
                .andExpect(jsonPath("$.linhas[0].unidadeGestoraId").value(3))
                .andExpect(jsonPath("$.linhas[1].unidadeGestoraId").doesNotExist())
                .andExpect(jsonPath("$.avisos[0]").value(org.hamcrest.Matchers.containsString("UG 999999")))
                .andExpect(jsonPath("$.classificacoes[?(@.tipo == 'ACAO' && @.codigo == '5843')].descricaoLei")
                        .value("AÇÃO DA PLANILHA"))
                .andExpect(jsonPath("$.fontes[0].fonteSugeridaId").value(tesouro))
                .andReturn().getResponse().getContentAsString();
        int ugPadrao = JsonPath.read(previa, "$.unidadeGestoraSugeridaId");

        String classificacoes = """
                [{"tipo":"FUNCAO","codigo":"03","descricao":"ESSENCIAL À JUSTIÇA"},
                 {"tipo":"SUBFUNCAO","codigo":"128","descricao":"FORMAÇÃO DE RECURSOS HUMANOS"},
                 {"tipo":"PROGRAMA","codigo":"4243","descricao":"PROGRAMA DA PLANILHA"},
                 {"tipo":"ACAO","codigo":"5843","descricao":"AÇÃO DA PLANILHA"},
                 {"tipo":"NATUREZA","codigo":"3.3.90.39","descricao":"OUTROS SERVIÇOS DE TERCEIROS - PJ"},
                 {"tipo":"NATUREZA","codigo":"3.3.90.30","descricao":"MATERIAL DE CONSUMO"},
                 {"tipo":"NATUREZA","codigo":"3.3.90.14","descricao":"DIÁRIAS - CIVIL"}]""";
        // 1ª importação: três linhas (inclui 3.3.90.14, que não virá na 2ª)
        String primeira = """
                {"exercicio":2043,"unidadeGestoraId":%d,"substituir":false,"classificacoes":%s,
                 "fontes":[{"codigoLoa":"001.001.001","fonteId":%d}],
                 "linhas":[
                   {"unidadeGestoraId":3,"funcao":"03","subfuncao":"128","programa":"4243","acao":"5843",
                    "natureza":"3.3.90.39","fonteCodigo":"001.001.001","valor":100000},
                   {"funcao":"03","subfuncao":"128","programa":"4243","acao":"5843",
                    "natureza":"3.3.90.14","fonteCodigo":"001.001.001","valor":5000}]}
                """.formatted(ugPadrao, classificacoes, tesouro);
        mvc.perform(post("/api/v1/importacao-propostas/pos").with(administrador())
                        .contentType(MediaType.APPLICATION_JSON).content(primeira))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.classificacoesCriadas").value(2));

        String segunda = """
                {"exercicio":2043,"unidadeGestoraId":%d,"substituir":true,"classificacoes":%s,
                 "fontes":[{"codigoLoa":"001.001.001","fonteId":%d}],
                 "linhas":[
                   {"unidadeGestoraId":3,"funcao":"03","subfuncao":"128","programa":"4243","acao":"5843",
                    "natureza":"3.3.90.39","fonteCodigo":"001.001.001","valor":120000},
                   {"funcao":"03","subfuncao":"128","programa":"4243","acao":"5843",
                    "natureza":"3.3.90.30","fonteCodigo":"001.001.001","valor":30000}]}
                """.formatted(ugPadrao, classificacoes, tesouro);
        mvc.perform(post("/api/v1/importacao-propostas/pos").with(administrador())
                        .contentType(MediaType.APPLICATION_JSON).content(segunda))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dotacoesGravadas").value(2))
                .andExpect(jsonPath("$.valoresApagados").value(1))
                .andExpect(jsonPath("$.total").value(150000));

        mvc.perform(get("/api/v1/propostas-orcamentarias/2043").with(consulta()))
                .andExpect(jsonPath("$.linhas", hasSize(2)))
                .andExpect(jsonPath("$.totalPos").value(150000))
                .andExpect(jsonPath("$.linhas[?(@.natureza.codigo == '3.3.90.14')]", hasSize(0)));
    }

    @Test
    void guardaBaixaEExcluiArquivosDaPosEDaPloa() throws Exception {
        byte[] bytes = "%PDF-1.4 POS de teste".getBytes(StandardCharsets.UTF_8);
        var arquivo = new MockMultipartFile("arquivo", "POS 2044.pdf", "application/pdf", bytes);
        mvc.perform(multipart("/api/v1/propostas-orcamentarias/2044/pos/arquivos").file(arquivo).param("titulo", "POS")
                        .with(consulta()))
                .andExpect(status().isForbidden());
        String criado = mvc.perform(multipart("/api/v1/propostas-orcamentarias/2044/pos/arquivos").file(arquivo)
                        .param("titulo", "POS enviada à SFP").with(gestor()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.titulo").value("POS enviada à SFP"))
                .andReturn().getResponse().getContentAsString();
        int id = JsonPath.read(criado, "$.id");

        mvc.perform(get("/api/v1/propostas-orcamentarias/2044/pos/arquivos").with(consulta()))
                .andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(get("/api/v1/propostas-orcamentarias/2044/ploa/arquivos").with(consulta()))
                .andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/api/v1/arquivos-propostas/{id}/conteudo", id).with(consulta()))
                .andExpect(status().isOk()).andExpect(content().bytes(bytes));
        mvc.perform(delete("/api/v1/arquivos-propostas/{id}", id).with(consulta())).andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/arquivos-propostas/{id}", id).with(gestor())).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/propostas-orcamentarias/2044/xyz/arquivos").with(consulta()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/importacao-propostas/modelo-planilha").with(consulta()))
                .andExpect(status().isOk());
    }
}
