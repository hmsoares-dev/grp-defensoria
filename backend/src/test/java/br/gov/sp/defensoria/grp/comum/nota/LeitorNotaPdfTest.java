package br.gov.sp.defensoria.grp.comum.nota;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.util.Matrix;
import org.junit.jupiter.api.Test;

class LeitorNotaPdfTest {

    private static final String CHAVE_NFE = "35261190550101000129550010000004561000004569";
    private static final String CHAVE_NFSE = "35503081290550101000129000000000105726111234567890";

    /** Cada texto na sua posição: x e y a partir do alto da página, tamanho da letra. */
    private record T(float x, float y, float tamanho, String texto) {
    }

    private static T t(float x, float y, float tamanho, String texto) {
        return new T(x, y, tamanho, texto);
    }

    private static byte[] pdf(String marca, T... textos) {
        try (PDDocument d = new PDDocument(); ByteArrayOutputStream saida = new ByteArrayOutputStream()) {
            PDPage pagina = new PDPage(PDRectangle.A4);
            d.addPage(pagina);
            PDType1Font fonte = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            try (PDPageContentStream c = new PDPageContentStream(d, pagina)) {
                for (T t : textos) {
                    c.beginText();
                    c.setFont(fonte, t.tamanho);
                    c.newLineAtOffset(t.x, 842 - t.y);
                    c.showText(t.texto);
                    c.endText();
                }
                if (marca != null) {
                    c.beginText();
                    c.setFont(fonte, 60);
                    c.setTextMatrix(Matrix.getRotateInstance(Math.toRadians(45), 120, 250));
                    c.showText(marca);
                    c.endText();
                }
            }
            d.save(saida);
            return saida.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static T[] nacional() {
        return new T[] {t(30, 60, 6, "CHAVE DE ACESSO DA NFS-e"), t(30, 70, 8, CHAVE_NFSE),
            t(30, 90, 6, "NÚMERO DA NFS-e"), t(170, 90, 6, "COMPETÊNCIA DA NFS-e"), t(310, 90, 6, "DATA E HORA DA EMISSÃO DA NFS-e"),
            t(30, 100, 8, "1057"), t(170, 100, 8, "01/11/2026"), t(310, 100, 8, "30/11/2026 10:00:00"),
            t(30, 115, 6, "NÚMERO DA DPS"), t(170, 115, 6, "SÉRIE DA DPS"), t(310, 115, 6, "DATA E HORA DA EMISSÃO DA DPS"),
            t(30, 125, 8, "88"), t(170, 125, 8, "900"), t(310, 125, 8, "29/11/2026 09:00:00"),
            t(30, 150, 7, "PRESTADOR / FORNECEDOR"), t(170, 150, 6, "CNPJ / CPF / NIF"), t(170, 160, 8, "90.550.101/0001-29"),
            t(30, 200, 7, "TOMADOR / ADQUIRENTE"), t(170, 200, 6, "CNPJ / CPF / NIF"), t(170, 210, 8, "08.036.157/0001-89"),
            t(30, 400, 6, "VALOR DA OPERAÇÃO / SERVIÇO"), t(170, 400, 6, "DESCONTO INCONDICIONADO"), t(310, 400, 6, "VALOR LÍQUIDO DA NFS-e"),
            t(30, 410, 8, "R$ 4.180,50"), t(170, 410, 8, "-"), t(310, 410, 8, "R$ 3.900,00")};
    }

    @Test
    void notaDeServicoNacional() {
        NotaFiscal esperada = new NotaFiscal("NFS-e nacional", "1057", LocalDate.of(2026, 11, 30), new BigDecimal("4180.50"),
                "90550101000129", null, null, null, CHAVE_NFSE, false);
        assertThat(LeitorNotaPdf.ler(pdf(null, nacional()))).isEqualTo(esperada);
        assertThat(LeitorNotaPdf.ler(pdf("CANCELADA", nacional())).cancelada()).isTrue();
        assertThat(LeitorNotaPdf.ler(pdf("CANCELADA", nacional())).numero()).isEqualTo("1057");
    }

    @Test
    void notaDeProduto() {
        byte[] danfe = pdf(null, t(300, 60, 6, "CHAVE DE ACESSO"), t(300, 70, 8, CHAVE_NFE.replaceAll("(.{4})(?=.)", "$1 ")),
                t(480, 100, 6, "DATA DA EMISSÃO"), t(500, 110, 8, "30/11/2026"),
                t(30, 200, 6, "VALOR DO FRETE"), t(460, 200, 6, "VALOR TOTAL DA NOTA"), t(90, 210, 8, "0,00"), t(535, 210, 8, "1.234,50"),
                t(30, 400, 6, "VALOR TOTAL DOS SERVIÇOS"), t(60, 410, 8, "10,00"),
                t(30, 500, 6, "NF-e referenciada 35261111222333000181550010000000011000000010"));
        assertThat(LeitorNotaPdf.ler(danfe)).isEqualTo(new NotaFiscal("NF-e", "456", LocalDate.of(2026, 11, 30),
                new BigDecimal("1234.50"), "90550101000129", null, null, null, CHAVE_NFE, false));
    }

    @Test
    void notaDePrefeituraComDadosAoLado() {
        byte[] nota = pdf(null, t(420, 40, 7, "Número da Nota"), t(440, 52, 10, "00001234"), t(420, 66, 7, "Data e Hora de Emissão"),
                t(430, 78, 10, "05/12/2026 08:12:13"), t(230, 110, 9, "PRESTADOR DE SERVIÇOS"), t(120, 124, 9, "CPF/CNPJ: 90.550.101/0001-29"),
                t(230, 170, 9, "TOMADOR DE SERVIÇOS"), t(120, 184, 9, "CPF/CNPJ: 08.036.157/0001-89"),
                t(150, 500, 12, "VALOR TOTAL DO SERVIÇO = R$ 987,65"));
        assertThat(LeitorNotaPdf.ler(nota)).isEqualTo(new NotaFiscal("Nota", "1234", LocalDate.of(2026, 12, 5), new BigDecimal("987.65"),
                "90550101000129", null, null, null, null, false));
    }

    @Test
    void naDuvidaDeixaParaAPessoa() {
        NotaFiscal n = LeitorNotaPdf.ler(pdf(null, t(30, 40, 8, "Número da Nota: 10"), t(30, 60, 8, "Número da Nota: 11"),
                t(30, 80, 8, "Data de Emissão: 31/02/2026"), t(30, 100, 8, "Número da Nota Substituída: 9"), t(30, 120, 8, "Valor dos Serviços: R$ 0,00")));
        assertThat(n).isEqualTo(NotaFiscal.vazia());
        assertThatExceptionOfType(RegraNegocioException.class).isThrownBy(() -> LeitorNotaPdf.ler("%PDF-1.7 quebrado".getBytes()));
    }

    @Test
    void carimboSobreImagemNaoETextoDeNota() {
        assertThat(LeitorNotaPdf.temTextoDeNota("Documento assinado digitalmente por Fulano de Tal em 30/11/2026, código 1234567")).isFalse();
        assertThat(LeitorNotaPdf.temTextoDeNota("CNPJ 90.550.101/0001-29 sem valor")).isFalse();
        assertThat(LeitorNotaPdf.temTextoDeNota("CNPJ: 90.550.101/0001-29 Valor R$ 1.234,56")).isTrue();
    }
}
