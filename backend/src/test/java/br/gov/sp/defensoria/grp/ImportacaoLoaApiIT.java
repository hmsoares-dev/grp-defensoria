package br.gov.sp.defensoria.grp;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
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

/** Arquivos da LOA e importação da despesa fixada a partir do PDF (PDF montado no teste com o texto da LOA 2026). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(ClassificacaoApiIT.Banco.class)
class ImportacaoLoaApiIT {

    @Autowired
    MockMvc mvc;
    @Autowired
    org.springframework.jdbc.core.JdbcTemplate jdbc;

    static RequestPostProcessor administrador() {
        return jwt().jwt(j -> j.subject("admin.loa")).authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRADOR"));
    }

    static RequestPostProcessor gestor() {
        return jwt().jwt(j -> j.subject("gestor.loa")).authorities(new SimpleGrantedAuthority("ROLE_GESTOR"));
    }

    static RequestPostProcessor consulta() {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_CONSULTA"));
    }

    static String recurso(String nome) throws IOException {
        try (var in = ImportacaoLoaApiIT.class.getResourceAsStream(nome)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** PDF de 4 páginas: capa com a lei, as duas páginas da Defensoria e o começo de outro órgão. Exercício 2040. */
    static byte[] pdfLoa() throws IOException {
        List<String> paginas = List.of(
                "Orçamento do Estado 2040 Governo do Estado de São Paulo\nLEI Nº 99.001, DE 05 DE JANEIRO DE 2040",
                recurso("/loa/pagina-547.txt").replace("2026", "2040"),
                recurso("/loa/pagina-548.txt").replace("2026", "2040"),
                "Orçamento do Estado 2040 Governo do Estado de São Paulo\n#101000 - ASSEMBLEIA LEGISLATIVA#1\n"
                        + "PROGRAMAÇÃO DA UNIDADE ORÇAMENTÁRIA\n01.031.0100.1111 OUTRA AÇÃO 999");
        try (var doc = new PDDocument(); var saida = new ByteArrayOutputStream()) {
            var fonte = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            for (String texto : paginas) {
                var pagina = new PDPage(PDRectangle.A4);
                doc.addPage(pagina);
                try (var cs = new PDPageContentStream(doc, pagina)) {
                    float y = 800;
                    for (String linha : texto.split("\\R")) {
                        cs.beginText();
                        cs.setFont(fonte, 8);
                        cs.newLineAtOffset(30, y);
                        cs.showText(linha.replace("\t", " "));
                        cs.endText();
                        y -= 11;
                    }
                }
            }
            doc.save(saida);
            return saida.toByteArray();
        }
    }

    @Test
    void leOPdfMostraAPreviaEGravaComValoresCorrigidos() throws Exception {
        var pdf = new MockMultipartFile("arquivo", "LOA 2040.pdf", "application/pdf", pdfLoa());

        mvc.perform(multipart("/api/v1/importacao-loa/leitura").file(pdf).with(gestor()))
                .andExpect(status().isForbidden());

        String previa = mvc.perform(multipart("/api/v1/importacao-loa/leitura").file(pdf).with(administrador()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exercicio").value(2040))
                .andExpect(jsonPath("$.numeroLei").value("99.001"))
                .andExpect(jsonPath("$.dataLei").value("2040-01-05"))
                .andExpect(jsonPath("$.totalUnidade").value(1860084465))
                .andExpect(jsonPath("$.totalLido").value(1860084465))
                .andExpect(jsonPath("$.linhas", hasSize(16)))
                .andExpect(jsonPath("$.avisos", hasSize(0)))
                .andExpect(jsonPath("$.loaExistente").doesNotExist())
                .andExpect(jsonPath("$.classificacoes[?(@.tipo == 'SUBFUNCAO' && @.codigo == '092')].existente").value(true))
                .andExpect(jsonPath("$.classificacoes[?(@.tipo == 'ACAO' && @.codigo == '6288')].existente").value(false))
                .andReturn().getResponse().getContentAsString();

        List<Integer> tesouro = JsonPath.read(previa, "$.fontes[?(@.codigoLoa == '1.500.10')].fonteSugeridaId");
        List<Integer> ug = List.of((Integer) JsonPath.read(previa, "$.unidadeGestoraSugeridaId"));
        int ugId = ug.getFirst();

        // Grava duas linhas; a fonte 1.771.40 vira fonte nova; descrição da ação e um valor corrigidos
        String corpo = """
                {"exercicio":2040,"numeroLei":"99.001","dataLei":"2040-01-05","unidadeGestoraId":%d,
                 "classificacoes":[
                   {"tipo":"FUNCAO","codigo":"03","descricao":"ESSENCIAL À JUSTIÇA"},
                   {"tipo":"SUBFUNCAO","codigo":"092","descricao":"REPRESENTAÇÃO JUDICIAL E EXTRAJUDICIAL"},
                   {"tipo":"PROGRAMA","codigo":"4200","descricao":"ASSISTÊNCIA JURÍDICA, INTEGRAL E GRATUITA"},
                   {"tipo":"ACAO","codigo":"6288","descricao":"GESTÃO DOS RECURSOS HUMANOS (corrigida)"},
                   {"tipo":"NATUREZA","codigo":"3.1.00.00","descricao":"PESSOAL E ENCARGOS SOCIAIS"},
                   {"tipo":"NATUREZA","codigo":"3.3.00.00","descricao":"OUTRAS DESPESAS CORRENTES"}],
                 "fontes":[{"codigoLoa":"1.500.10","fonteId":%d},
                           {"codigoLoa":"1.771.40","fonteId":null,"descricao":"Recursos Vinculados - Teste 2040"}],
                 "linhas":[
                   {"funcao":"03","subfuncao":"092","programa":"4200","acao":"6288","natureza":"3.1.00.00",
                    "fonteCodigoLoa":"1.500.10","valor":153091573},
                   {"funcao":"03","subfuncao":"092","programa":"4200","acao":"6288","natureza":"3.3.00.00",
                    "fonteCodigoLoa":"1.771.40","valor":100}]}
                """.formatted(ugId, tesouro.getFirst());
        mvc.perform(post("/api/v1/importacao-loa").with(administrador()).contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loaCriada").value(true))
                .andExpect(jsonPath("$.dotacoesCriadas").value(2))
                .andExpect(jsonPath("$.fontesCriadas").value(1))
                .andExpect(jsonPath("$.total").value(153091673));

        mvc.perform(get("/api/v1/loas/2040").with(consulta()))
                .andExpect(jsonPath("$.numeroLei").value("99.001"))
                .andExpect(jsonPath("$.despesaFixada").value(153091673.00));
        mvc.perform(get("/api/v1/loas/2040/dotacoes").with(consulta()))
                .andExpect(jsonPath("$.itens", hasSize(2)))
                .andExpect(jsonPath("$.itens[0].acao.descricao").value("GESTÃO DOS RECURSOS HUMANOS (corrigida)"));

        // Importar de novo atualiza o valor em vez de duplicar
        mvc.perform(post("/api/v1/importacao-loa").with(administrador()).contentType(MediaType.APPLICATION_JSON)
                        .content(corpo.replace("\"valor\":100}", "\"valor\":250}")
                                .replace("\"fonteId\":null,\"descricao\":\"Recursos Vinculados - Teste 2040\"",
                                        "\"fonteId\":%d".formatted(fonteCriada()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loaCriada").value(false))
                .andExpect(jsonPath("$.dotacoesCriadas").value(0))
                .andExpect(jsonPath("$.dotacoesAtualizadas").value(1));
    }

    private int fonteCriada() throws Exception {
        String fontes = mvc.perform(get("/api/v1/fontes-recurso").with(consulta())).andReturn().getResponse()
                .getContentAsString();
        List<Integer> ids = JsonPath.read(fontes, "$[?(@.codigo == '1.771.40')].id");
        return ids.getFirst();
    }

    @Test
    void recusaArquivoQueNaoEALoa() throws Exception {
        var pdf = new MockMultipartFile("arquivo", "x.pdf", "application/pdf", "não é PDF".getBytes(StandardCharsets.UTF_8));
        mvc.perform(multipart("/api/v1/importacao-loa/leitura").file(pdf).with(administrador()))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void guardaBaixaEExcluiArquivoDaLoa() throws Exception {
        mvc.perform(post("/api/v1/loas").with(gestor()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"exercicio\":2041}"))
                .andExpect(status().isCreated());
        byte[] bytes = "%PDF-1.4 conteúdo de teste".getBytes(StandardCharsets.UTF_8);
        var arquivo = new MockMultipartFile("arquivo", "LOA 2041.pdf", "application/pdf", bytes);
        String criado = mvc.perform(multipart("/api/v1/loas/2041/arquivos").file(arquivo).param("titulo", "Lei publicada")
                        .with(gestor()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.titulo").value("Lei publicada"))
                .andExpect(jsonPath("$.tamanho").value(bytes.length))
                .andExpect(jsonPath("$.criadoPor").value("gestor.loa"))
                .andReturn().getResponse().getContentAsString();
        int id = JsonPath.read(criado, "$.id");

        mvc.perform(get("/api/v1/loas/2041/arquivos").with(consulta())).andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(get("/api/v1/arquivos-loa/{id}/conteudo", id).with(consulta()))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string("Content-Disposition", startsWith("inline")))
                .andExpect(content().bytes(bytes));

        // Página HTML não entra, nem disfarçada; uma antiga, já guardada, sai como arquivo comum e não abre no navegador
        byte[] html = "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8);
        for (String nome : new String[] {"lei.html", "lei.pdf"}) {
            mvc.perform(multipart("/api/v1/loas/2041/arquivos").file(new MockMultipartFile("arquivo", nome, "text/html", html))
                            .param("titulo", "Página").with(gestor()))
                    .andExpect(status().isUnprocessableContent());
        }
        jdbc.update("UPDATE orcamento.loa_arquivo SET tipo_conteudo = 'text/html', nome_arquivo = 'lei.html' WHERE id = ?", id);
        mvc.perform(get("/api/v1/arquivos-loa/{id}/conteudo", id).with(consulta()))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_OCTET_STREAM))
                .andExpect(header().string("Content-Disposition", startsWith("attachment")));
        mvc.perform(delete("/api/v1/arquivos-loa/{id}", id).with(consulta())).andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/arquivos-loa/{id}", id).with(gestor())).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/loas/2041/arquivos").with(consulta())).andExpect(jsonPath("$", hasSize(0)));
    }
}
