package br.gov.sp.defensoria.grp.portal.aplicacao;

import br.gov.sp.defensoria.grp.comum.Documento;
import br.gov.sp.defensoria.grp.comum.nota.NotaFiscalXml;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Compara o que o fornecedor digitou, e a empresa dona do acesso, com o que está no XML da nota. */
final class ConferenciaDaNota {

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private ConferenciaDaNota() {
    }

    /** Uma frase por diferença. O que o XML não traz não é comparado. */
    static List<String> divergencias(NotaFiscalXml xml, String numero, LocalDate emissao, BigDecimal valor, String fornecedor) {
        List<String> d = new ArrayList<>();
        if (xml.numero() != null && !semZeros(xml.numero()).equals(semZeros(numero))) {
            d.add("Número: informado %s, no XML %s.".formatted(numero.strip(), curto(xml.numero())));
        }
        if (xml.emissao() != null && !xml.emissao().equals(emissao)) {
            d.add("Emissão: informada %s, no XML %s.".formatted(DATA.format(emissao), DATA.format(xml.emissao())));
        }
        if (xml.valor() != null && xml.valor().compareTo(valor) != 0) {
            d.add("Valor: informado %s, no XML %s.".formatted(reais(valor), reais(xml.valor())));
        }
        if (xml.emitenteDocumento() != null && !xml.emitenteDocumento().equals(Documento.somenteAlfanumericos(fornecedor))) {
            boolean filial = xml.emitenteDocumento().length() == 14 && fornecedor.length() == 14
                    && xml.emitenteDocumento().substring(0, 8).equals(fornecedor.substring(0, 8));
            d.add("CNPJ de quem emitiu: %s%s, diferente do cadastro do fornecedor (%s).".formatted(curto(xml.emitenteDocumento()),
                    filial ? " (outra filial da mesma empresa)" : "", fornecedor));
        }
        if (xml.cancelada()) {
            d.add("O XML informa que a nota foi cancelada.");
        }
        return d;
    }

    /** "000.123" e "123" são o mesmo número de nota. */
    private static String semZeros(String numero) {
        return Documento.somenteAlfanumericos(numero).replaceFirst("^0+(?=.)", "");
    }

    /** O texto vem de fora e vai para a tela e para o banco. */
    private static String curto(String s) {
        return s.length() > 60 ? s.substring(0, 60) + "…" : s;
    }

    private static String reais(BigDecimal v) {
        return NumberFormat.getCurrencyInstance(Locale.of("pt", "BR")).format(v).replace('\u00A0', ' ');
    }
}
