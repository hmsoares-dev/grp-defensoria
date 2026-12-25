package br.gov.sp.defensoria.grp.comum;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ArquivoRecebidoTest {

    private static final byte[] HTML = "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8);

    private static byte[] planilha(Workbook livro) throws IOException {
        try (livro; var saida = new ByteArrayOutputStream()) {
            livro.createSheet("A").createRow(0).createCell(0).setCellValue("x");
            livro.write(saida);
            return saida.toByteArray();
        }
    }

    private static byte[] documento() throws IOException {
        try (var doc = new XWPFDocument(); var saida = new ByteArrayOutputStream()) {
            doc.createParagraph().createRun().setText("x");
            doc.write(saida);
            return saida.toByteArray();
        }
    }

    @Test
    void reconheceArquivosDeVerdadeEDefineOTipo() throws IOException {
        assertThat(ArquivoRecebido.conferir("Lei.PDF", "%PDF-1.7 ...".getBytes()).tipoConteudo()).isEqualTo("application/pdf");
        assertThat(ArquivoRecebido.conferir("a.xlsx", planilha(new XSSFWorkbook())).tipoConteudo()).endsWith("spreadsheetml.sheet");
        assertThat(ArquivoRecebido.conferir("a.xls", planilha(new HSSFWorkbook())).tipoConteudo()).isEqualTo("application/vnd.ms-excel");
        assertThat(ArquivoRecebido.conferir("a.docx", documento()).tipoConteudo()).endsWith("wordprocessingml.document");
        assertThat(ArquivoRecebido.conferir("f.jpeg", new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0}).tipoConteudo())
                .isEqualTo("image/jpeg");
        assertThat(ArquivoRecebido.conferir("f.png", new byte[] {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 0}).tipoConteudo())
                .isEqualTo("image/png");
    }

    @ParameterizedTest
    @ValueSource(strings = {"pagina.html", "imagem.svg", "programa.exe", "lote.zip", "macro.xlsm", "semextensao", "pdf"})
    void recusaTiposForaDaLista(String nome) {
        assertThatThrownBy(() -> ArquivoRecebido.conferir(nome, HTML)).isInstanceOf(RegraNegocioException.class)
                .hasMessageStartingWith("Tipo de arquivo não aceito");
    }

    @ParameterizedTest
    @ValueSource(strings = {"a.pdf", "a.png", "a.jpg", "a.doc", "a.docx", "a.xls", "a.xlsx", "a.odt", "a.ods"})
    void recusaConteudoDisfarcado(String nome) {
        assertThatThrownBy(() -> ArquivoRecebido.conferir(nome, HTML)).isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("não corresponde à extensão");
    }

    @Test
    void trocaBarrasDoNomeEMantemAExtensao() {
        byte[] pdf = "%PDF-1.4".getBytes();
        assertThat(ArquivoRecebido.conferir("..\\x/y.pdf", pdf).nome()).isEqualTo(".._x_y.pdf");
        assertThat(ArquivoRecebido.conferir("n".repeat(300) + ".pdf", pdf).nome()).hasSize(255).endsWith(".pdf");
    }
}
