package br.gov.sp.defensoria.grp.portal.aplicacao;

import br.gov.sp.defensoria.grp.comum.Documento;
import br.gov.sp.defensoria.grp.comum.nota.NotaFiscal;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Compara o que o fornecedor digitou, e a empresa dona do acesso, com o que está no XML ou no PDF da nota. */
final class ConferenciaDaNota {

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private ConferenciaDaNota() {
    }

    /** Uma frase por diferença. O que o arquivo não traz não é comparado. A origem é "XML" ou "PDF". */
    static List<String> divergencias(NotaFiscal lida, String origem, String numero, LocalDate emissao, BigDecimal valor,
                                     String fornecedor) {
        List<String> d = new ArrayList<>();
        if (lida.numero() != null && !semZeros(lida.numero()).equals(semZeros(numero))) {
            d.add("Número: informado %s, no %s %s.".formatted(numero.strip(), origem, curto(lida.numero())));
        }
        if (lida.emissao() != null && !lida.emissao().equals(emissao)) {
            d.add("Emissão: informada %s, no %s %s.".formatted(DATA.format(emissao), origem, DATA.format(lida.emissao())));
        }
        if (lida.valor() != null && lida.valor().compareTo(valor) != 0) {
            d.add("Valor: informado %s, no %s %s.".formatted(reais(valor), origem, reais(lida.valor())));
        }
        if (lida.emitenteDocumento() != null && !lida.emitenteDocumento().equals(Documento.somenteAlfanumericos(fornecedor))) {
            boolean filial = lida.emitenteDocumento().length() == 14 && fornecedor.length() == 14
                    && lida.emitenteDocumento().substring(0, 8).equals(fornecedor.substring(0, 8));
            d.add("CNPJ de quem emitiu: %s%s, diferente do cadastro do fornecedor (%s).".formatted(curto(lida.emitenteDocumento()),
                    filial ? " (outra filial da mesma empresa)" : "", fornecedor));
        }
        if (lida.cancelada()) {
            d.add("O " + origem + " informa que a nota foi cancelada" + ("PDF".equals(origem) ? " ou substituída." : "."));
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
