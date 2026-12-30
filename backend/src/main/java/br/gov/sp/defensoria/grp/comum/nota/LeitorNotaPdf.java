package br.gov.sp.defensoria.grp.comum.nota;

import br.gov.sp.defensoria.grp.comum.Documento;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import java.io.IOException;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;

/**
 * Lê número, emissão, valor e CNPJ de quem emitiu no texto de uma nota em PDF. Cada prefeitura tem um desenho de nota,
 * então a leitura procura os nomes dos campos e o que está ao lado ou logo abaixo deles, e a chave de acesso. O que não
 * for encontrado, ou aparecer com valores diferentes, vem nulo: é melhor a pessoa digitar do que receber um dado errado.
 */
public final class LeitorNotaPdf {

    private static final int PAGINAS_LIDAS = 3;
    /** Folga entre duas palavras, em tamanhos de letra, que separa um campo do outro. */
    private static final float FOLGA_ENTRE_CAMPOS = 0.9f;
    private static final float LARGURA_MAXIMA = 250;

    private static final Pattern CPF_OU_CNPJ = Pattern.compile(
            "(?<![0-9A-Z])([0-9A-Z]{2}\\.?[0-9A-Z]{3}\\.?[0-9A-Z]{3}/?[0-9A-Z]{4}-?\\d{2}|\\d{3}\\.?\\d{3}\\.?\\d{3}-?\\d{2})(?![0-9A-Z])");
    private static final Pattern QUALQUER_VALOR = Pattern.compile("(?<!\\d)\\d{1,3}(\\.?\\d{3})*,\\d{2}(?!\\d)");

    private static final Pattern NUMERO = Pattern.compile("^(?:N[O.]*\\s*)?(\\d{1,3}(?:\\.\\d{3})+|\\d{1,15})$");
    private static final Pattern DATA = Pattern.compile("^(\\d{2})/(\\d{2})/(\\d{4})(?!\\d)");
    private static final Pattern VALOR = Pattern.compile("^(?:R\\$\\s*)?(\\d{1,3}(?:\\.\\d{3}){0,4}|\\d{1,13}),(\\d{2})$");

    private static final Pattern ROTULO_NUMERO = Pattern.compile(
            "\\b(?:NUMERO|N[O.]+) D[AE] (?:NFS-?E|NF-?E|NOTA(?: FISCAL)?)\\b|\\b(?:NFS-?E|NOTA FISCAL(?: DE SERVICOS?)?(?: ELETRONICA)?(?: - NFS-?E)?) N[O.]+(?![A-Z])");
    private static final Pattern ROTULO_EMISSAO = Pattern.compile(
            "\\bDATA (?:E HORA )?(?:D[AE] )?EMISSAO(?: DA (?:NFS-?E|NF-?E|NOTA(?: FISCAL)?))?\\b|\\bEMITID[AO] EM\\b");
    private static final Pattern ROTULO_VALOR_SERVICO = Pattern.compile(
            "\\bVALOR (?:TOTAL |BRUTO )?D[AO]S?(?: OPERACAO ?/)? ?SERVICOS?(?: PRESTADOS?)?\\b");
    private static final Pattern ROTULO_VALOR_NOTA = Pattern.compile("\\bVALOR (?:TOTAL|BRUTO) DA (?:NFS-?E|NF-?E|NOTA(?: FISCAL)?)\\b");

    /** UF, ano e mês, CNPJ, modelo, série, número, tipo de emissão, código e dígito. */
    private static final Pattern CHAVE_NFE = Pattern.compile("(?<!\\d)\\d{6}([0-9A-Z]{12}\\d{2})\\d{5}(\\d{9})\\d{10}(?!\\d)");
    /** Município, ambiente, tipo de inscrição (2 é CNPJ), CNPJ, número, ano e mês, código e dígito. */
    private static final Pattern CHAVE_NFSE = Pattern.compile("(?<!\\d)\\d{8}2([0-9A-Z]{12}\\d{2})(\\d{13})\\d{4}[0-9A-Z]{9}\\d(?!\\d)");

    private LeitorNotaPdf() {
    }

    /** Toda nota tem o CNPJ ou CPF das partes e um valor. Sem eles em texto, a página é uma imagem com carimbo ou outro documento. */
    public static boolean temTextoDeNota(String texto) {
        String t = simples(texto);
        return QUALQUER_VALOR.matcher(t).find() && CPF_OU_CNPJ.matcher(t).results().anyMatch(m -> documentoValido(m.group(1)) != null);
    }

    public static boolean ePdf(byte[] conteudo) {
        int fim = Math.min(conteudo.length, 1024);
        return new String(conteudo, 0, fim, java.nio.charset.StandardCharsets.ISO_8859_1).contains("%PDF-");
    }

    public static NotaFiscal ler(byte[] conteudo) {
        Pagina texto;
        try (PDDocument pdf = Loader.loadPDF(conteudo)) {
            texto = new Pagina();
            texto.getText(pdf);
        } catch (IOException | RuntimeException | StackOverflowError e) {
            throw new RegraNegocioException("Não foi possível ler o PDF da nota. Digite os dados ou baixe o documento de novo.");
        }
        return ler(texto.linhas(), texto.inclinado.toString());
    }

    private static NotaFiscal ler(List<List<Campo>> linhas, String marcaDagua) {
        String numero = procurar(linhas, ROTULO_NUMERO, LeitorNotaPdf::numero);
        LocalDate emissao = procurar(linhas, ROTULO_EMISSAO, LeitorNotaPdf::data);
        BigDecimal valorNota = procurar(linhas, ROTULO_VALOR_NOTA, LeitorNotaPdf::valor);
        BigDecimal valorServico = procurar(linhas, ROTULO_VALOR_SERVICO, LeitorNotaPdf::valor);
        boolean cancelada = simples(marcaDagua).replace(" ", "").matches(".*(CANCELADA|SUBSTITUIDA).*")
                || linhas.stream().flatMap(List::stream).anyMatch(c -> c.texto.matches("((NOTA( FISCAL)?|NFS-?E|NF-?E) )?CANCELADA"));

        Matcher nfe = chave(linhas, CHAVE_NFE, LeitorNotaPdf::digitoConfere);
        if (nfe != null) {
            return new NotaFiscal("NF-e", semZeros(nfe.group(2)), emissao, valorNota, documentoValido(nfe.group(1)), null, null, null,
                    nfe.group(), cancelada);
        }
        Matcher nfse = chave(linhas, CHAVE_NFSE, c -> true);
        BigDecimal valor = valorServico != null ? valorServico : valorNota;
        if (nfse != null) {
            return new NotaFiscal("NFS-e nacional", numero != null ? numero : semZeros(nfse.group(2)), emissao, valor,
                    documentoValido(nfse.group(1)), null, null, null, nfse.group(), cancelada);
        }
        return new NotaFiscal("Nota", numero, emissao, valor, prestador(linhas), null, null, null, null, cancelada);
    }

    /** O valor do campo com esse nome; nulo se não achar ou se houver mais de um valor diferente. */
    private static <T> T procurar(List<List<Campo>> linhas, Pattern rotulo, Function<String, T> converter) {
        Set<T> achados = new LinkedHashSet<>();
        for (int i = 0; i < linhas.size(); i++) {
            List<Campo> linha = linhas.get(i);
            for (int j = 0; j < linha.size(); j++) {
                Campo c = linha.get(j);
                Matcher m = rotulo.matcher(c.texto);
                if (!m.find()) {
                    continue;
                }
                String resto = c.texto.substring(m.end()).replace("(R$)", "").replaceFirst("^[\\s:=\\-]+", "");
                T achado = null;
                if (!resto.isEmpty()) {
                    achado = converter.apply(resto);
                } else if (m.start() == 0) {
                    achado = j + 1 < linha.size() ? converter.apply(linha.get(j + 1).texto) : null;
                    if (achado == null) {
                        float fim = j + 1 < linha.size() ? linha.get(j + 1).x0 : c.x0 + LARGURA_MAXIMA;
                        Campo abaixo = abaixo(linhas, i, c, fim);
                        achado = abaixo == null ? null : converter.apply(abaixo.texto);
                    }
                }
                if (achado != null) {
                    achados.add(achado);
                }
            }
        }
        return achados.size() == 1 ? achados.iterator().next() : null;
    }

    /** O primeiro campo na mesma coluna, logo abaixo do nome. */
    private static Campo abaixo(List<List<Campo>> linhas, int linha, Campo rotulo, float fim) {
        float limite = rotulo.y + Math.max(28, rotulo.tamanho * 3);
        for (int i = linha + 1; i < linhas.size(); i++) {
            for (Campo c : linhas.get(i)) {
                if (c.pagina != rotulo.pagina || c.y > limite) {
                    return null;
                }
                float meio = (c.x0 + c.x1) / 2;
                if (meio >= rotulo.x0 - 3 && meio < fim) {
                    return c;
                }
            }
        }
        return null;
    }

    /** A primeira chave de acesso. A de uma nota substituída ou citada vem depois, nas informações complementares. */
    private static Matcher chave(List<List<Campo>> linhas, Pattern formato, java.util.function.Predicate<String> confere) {
        for (List<Campo> linha : linhas) {
            for (Campo c : linha) {
                Matcher m = formato.matcher(c.texto.replaceAll("[ .]", ""));
                if (!c.texto.contains("SUBST") && m.find() && documentoValido(m.group(1)) != null && confere.test(m.group())) {
                    return m;
                }
            }
        }
        return null;
    }

    /** O primeiro CNPJ ou CPF depois do título do prestador e antes do título do tomador. */
    private static String prestador(List<List<Campo>> linhas) {
        boolean dentro = false;
        for (List<Campo> linha : linhas) {
            for (Campo c : linha) {
                if (c.texto.matches("(DADOS D[OE] )?(PRESTADOR|EMITENTE)\\b.*")) {
                    dentro = true;
                } else if (c.texto.matches("(DADOS D[OE] )?(TOMADOR|DESTINATARIO|INTERMEDIARIO)\\b.*")) {
                    if (dentro) {
                        return null;
                    }
                }
                Matcher m = CPF_OU_CNPJ.matcher(c.texto);
                while (dentro && m.find()) {
                    String d = documentoValido(m.group(1));
                    if (d != null) {
                        return d;
                    }
                }
            }
        }
        return null;
    }

    private static String documentoValido(String s) {
        String d = Documento.somenteAlfanumericos(s);
        return Documento.cnpjValido(d) || Documento.cpfValido(d) ? d : null;
    }

    /** Dígito verificador da chave da NF-e: módulo 11, com pesos de 2 a 9 a partir do fim. */
    private static boolean digitoConfere(String chave) {
        int soma = 0;
        int ultimo = chave.length() - 1;
        for (int i = 0; i < ultimo; i++) {
            soma += (chave.charAt(ultimo - 1 - i) - '0') * (2 + i % 8);
        }
        int resto = soma % 11;
        return chave.charAt(ultimo) - '0' == (resto < 2 ? 0 : 11 - resto);
    }

    private static String numero(String s) {
        Matcher m = NUMERO.matcher(s);
        return m.find() ? semZeros(m.group(1).replace(".", "")) : null;
    }

    private static String semZeros(String s) {
        return s.replaceFirst("^0+(?=.)", "");
    }

    private static LocalDate data(String s) {
        Matcher m = DATA.matcher(s);
        try {
            return m.find() ? LocalDate.of(Integer.parseInt(m.group(3)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1))) : null;
        } catch (DateTimeException e) {
            return null;
        }
    }

    private static BigDecimal valor(String s) {
        Matcher m = VALOR.matcher(s);
        BigDecimal v = m.find() ? new BigDecimal(m.group(1).replace(".", "") + "." + m.group(2)) : null;
        return v == null || v.signum() == 0 ? null : v;
    }

    /** Maiúsculas, sem acentos e com um espaço só. "Nº" vira "NO". */
    private static String simples(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFKD).replaceAll("\\p{M}", "").toUpperCase(Locale.ROOT)
                .replaceAll("[\\s\\u00A0]+", " ").strip();
    }

    /** Palavras vizinhas, com a posição na página. */
    private record Campo(String texto, int pagina, float x0, float x1, float y, float tamanho) {
        Campo mais(Campo c) {
            return new Campo(texto + " " + c.texto, pagina, x0, c.x1, y, tamanho);
        }
    }

    /** Guarda cada palavra com a posição. O texto inclinado, como a marca "CANCELADA", fica à parte. */
    private static final class Pagina extends PDFTextStripper {

        private final List<Campo> palavras = new ArrayList<>();
        private final StringBuilder inclinado = new StringBuilder();

        Pagina() {
            setSortByPosition(true);
            setEndPage(PAGINAS_LIDAS);
        }

        @Override
        protected void processTextPosition(TextPosition t) {
            float deitado = Math.abs(t.getTextMatrix().getShearY());
            float reto = Math.abs(t.getTextMatrix().getScaleX());
            if (Math.min(deitado, reto) > 0.1f * Math.max(deitado, reto)) {
                inclinado.append(t.getUnicode());
            } else {
                super.processTextPosition(t);
            }
        }

        @Override
        protected void writeString(String texto, List<TextPosition> letras) {
            // o trecho pode trazer a linha inteira, com espaços: separa palavra por palavra, cada uma com a sua posição
            int inicio = 0;
            for (int i = 0; i <= letras.size(); i++) {
                if (i == letras.size() || letras.get(i).getUnicode().isBlank()) {
                    guardar(letras.subList(inicio, i));
                    inicio = i + 1;
                }
            }
        }

        private void guardar(List<TextPosition> letras) {
            StringBuilder s = new StringBuilder();
            letras.forEach(l -> s.append(l.getUnicode()));
            String limpo = simples(s.toString());
            if (limpo.isEmpty() || limpo.equals("R$")) {
                return;
            }
            TextPosition a = letras.getFirst();
            TextPosition z = letras.getLast();
            palavras.add(new Campo(limpo, getCurrentPageNo(), a.getXDirAdj(), z.getXDirAdj() + z.getWidthDirAdj(), a.getYDirAdj(),
                    Math.max(1, a.getFontSizeInPt())));
        }

        /** De cima para baixo e da esquerda para a direita, com as palavras próximas juntas em um campo. */
        List<List<Campo>> linhas() {
            palavras.sort(Comparator.comparingInt(Campo::pagina).thenComparing(Campo::y));
            List<List<Campo>> soltas = new ArrayList<>();
            for (Campo p : palavras) {
                Campo base = soltas.isEmpty() ? null : soltas.getLast().getFirst();
                if (base == null || base.pagina != p.pagina || p.y - base.y > 0.4f * Math.min(base.tamanho, p.tamanho)) {
                    soltas.add(new ArrayList<>());
                }
                soltas.getLast().add(p);
            }
            List<List<Campo>> linhas = new ArrayList<>();
            for (List<Campo> solta : soltas) {
                solta.sort(Comparator.comparing(Campo::x0));
                List<Campo> linha = new ArrayList<>();
                for (Campo p : solta) {
                    if (!linha.isEmpty() && p.x0 - linha.getLast().x1 < FOLGA_ENTRE_CAMPOS * p.tamanho) {
                        linha.set(linha.size() - 1, linha.getLast().mais(p));
                    } else {
                        linha.add(p);
                    }
                }
                linhas.add(linha);
            }
            return linhas;
        }
    }
}
