package br.gov.sp.defensoria.grp.portal.aplicacao;

import br.gov.sp.defensoria.grp.comum.ArquivoRecebido;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import java.io.IOException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.text.PDFTextStripper;

/** Confere os PDFs do fornecedor: só PDF, sem senha para abrir e, se a regra pedir, com texto (não digitalizado). */
final class PdfComTexto {

    /** Um PDF só de imagem não tem texto nenhum; o mínimo ignora um carimbo ou número de página. */
    private static final int LETRAS_MINIMAS = 50;
    private static final int PAGINAS_OLHADAS = 5;

    private PdfComTexto() {
    }

    static ArquivoRecebido conferir(String rotulo, String nome, byte[] conteudo, boolean exigeTexto) {
        ArquivoRecebido arquivo = ArquivoRecebido.conferir(nome, conteudo);
        if (!"application/pdf".equals(arquivo.tipoConteudo())) {
            throw new RegraNegocioException(rotulo + ": envie o arquivo em PDF.");
        }
        try (PDDocument pdf = Loader.loadPDF(conteudo)) {
            if (pdf.getNumberOfPages() == 0) {
                throw new RegraNegocioException(rotulo + ": o PDF não tem páginas.");
            }
            if (exigeTexto && !temTexto(pdf)) {
                throw new RegraNegocioException(rotulo + ": o arquivo “" + arquivo.nome() + "” é uma imagem digitalizada. "
                        + "Envie o PDF original, baixado do site que emitiu o documento, em que dá para selecionar o texto.");
            }
        } catch (InvalidPasswordException e) {
            throw new RegraNegocioException(rotulo + ": o PDF pede senha para abrir. Envie uma versão sem senha.");
        } catch (RegraNegocioException e) {
            throw e;
        } catch (IOException | RuntimeException | StackOverflowError e) {
            throw new RegraNegocioException(rotulo + ": não foi possível ler o PDF. Baixe o documento de novo e envie outra vez.");
        }
        return arquivo;
    }

    private static boolean temTexto(PDDocument pdf) throws IOException {
        PDFTextStripper leitor = new PDFTextStripper();
        leitor.setEndPage(PAGINAS_OLHADAS);
        return leitor.getText(pdf).codePoints().filter(Character::isLetterOrDigit).limit(LETRAS_MINIMAS).count() >= LETRAS_MINIMAS;
    }
}
