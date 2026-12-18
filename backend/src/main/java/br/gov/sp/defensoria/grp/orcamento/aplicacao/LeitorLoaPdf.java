package br.gov.sp.defensoria.grp.orcamento.aplicacao;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import java.io.IOException;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;

/**
 * Lê o PDF da LOA do Estado de São Paulo (publicação "Orçamento do Estado") e extrai a despesa fixada de uma
 * unidade orçamentária (ex.: 42001 - Defensoria Pública do Estado), no quadro "Programação da Unidade
 * Orçamentária": programa de trabalho (função.subfunção.programa.ação) x grupo de despesa x fonte.
 * Também tenta achar o número e a data da lei e o exercício.
 */
public final class LeitorLoaPdf {

    /** Grupos de despesa como aparecem na LOA, com a natureza (nível de grupo) correspondente no GRP. */
    public enum GrupoDespesa {
        PESSOAL("PESSOAL E ENCARGOS SOCIAIS", "3.1.00.00"),
        JUROS("JUROS E ENCARGOS DA DIVIDA", "3.2.00.00"),
        OUTRAS_CORRENTES("OUTRAS DESPESAS CORRENTES", "3.3.00.00"),
        INVESTIMENTOS("INVESTIMENTOS", "4.4.00.00"),
        INVERSOES("INVERSOES FINANCEIRAS", "4.5.00.00"),
        AMORTIZACAO("AMORTIZACAO DA DIVIDA", "4.6.00.00"),
        RESERVA("RESERVA DE CONTINGENCIA", "9.9.99.99");

        final String texto;
        public final String natureza;

        GrupoDespesa(String texto, String natureza) {
            this.texto = texto;
            this.natureza = natureza;
        }

        static GrupoDespesa de(String normalizado) {
            for (GrupoDespesa g : values()) if (g.texto.equals(normalizado)) return g;
            return null;
        }

        static boolean comecoDeAlgum(String normalizado) {
            for (GrupoDespesa g : values()) if (g.texto.startsWith(normalizado)) return true;
            return false;
        }
    }

    public record Linha(String funcao, String subfuncao, String programa, String acao, GrupoDespesa grupo,
                        String fonteCodigo, String fonteDescricao, BigDecimal valor) {
    }

    public record Resultado(Integer exercicio, String numeroLei, LocalDate dataLei, String unidadeCodigo,
                            String unidadeNome, BigDecimal totalUnidade, Map<String, String> funcoes,
                            Map<String, String> subfuncoes, Map<String, String> programas, Map<String, String> acoes,
                            List<Linha> linhas, List<String> avisos) {
    }

    private static final Pattern EXERCICIO = Pattern.compile("ORCAMENTO DO ESTADO (\\d{4})");
    private static final Pattern LEI = Pattern.compile(
            "LEI N\\S{0,2}\\s*(\\d{1,3}(?:\\.\\d{3})*)\\s*,?\\s*DE\\s+(\\d{1,2})\\s+DE\\s+([A-Z]+)\\s+DE\\s+(\\d{4})");
    private static final Pattern MARCADOR = Pattern.compile("#\\d(\\d{5}) - .*#\\d");
    private static final Pattern UNIDADE = Pattern.compile("^UNIDADE:\\s*(\\d{5})\\s*-\\s*(.*?)\\s+([\\d.]+)$");
    private static final Pattern NUMERO_NO_FIM = Pattern.compile("^(.*?)\\s*(\\d{1,3}(?:\\.\\d{3})*(?:,\\d{2})?)$");
    private static final Pattern PROGRAMA = Pattern.compile("^PROGRAMA:\\s*(\\d{4})\\s+(.*?)\\s*(\\d{1,3}(?:\\.\\d{3})*)?$");
    private static final Pattern ACAO = Pattern.compile(
            "^(\\d{2})\\.(\\d{3})\\.(\\d{4})\\.(\\d{4})\\s+(.*?)\\s*(\\d{1,3}(?:\\.\\d{3})*(?:,\\d{2})?)?$");
    private static final Pattern FONTE = Pattern.compile("^(\\d\\.\\d{3}\\.\\d{2})\\s*-\\s*(.*)$");
    private static final Pattern ITEM_RESUMO = Pattern.compile("^(\\d{2,4})\\s*-\\s*(.*?)\\s+(\\d{1,3}(?:\\.\\d{3})*)$");
    private static final List<String> MESES = List.of("JANEIRO", "FEVEREIRO", "MARCO", "ABRIL", "MAIO", "JUNHO",
            "JULHO", "AGOSTO", "SETEMBRO", "OUTUBRO", "NOVEMBRO", "DEZEMBRO");

    private LeitorLoaPdf() {
    }

    /** Lê o PDF. Só as páginas da unidade pedida (e as primeiras, para achar a lei) são interpretadas. */
    public static Resultado ler(byte[] pdf, String unidade) {
        List<String> inicio = new ArrayList<>();
        List<String> paginasUnidade = new ArrayList<>();
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            PDFTextStripper leitor = new PDFTextStripper();
            leitor.setSortByPosition(true);
            boolean dentro = false;
            int total = doc.getNumberOfPages();
            for (int i = 1; i <= total; i++) {
                leitor.setStartPage(i);
                leitor.setEndPage(i);
                String texto = leitor.getText(doc);
                if (i <= 40) inicio.add(texto);
                String norm = normalizar(texto);
                boolean ehDaUnidade = Pattern.compile("UNIDADE:\\s*" + Pattern.quote(unidade) + "\\b").matcher(norm).find()
                        && norm.contains("PROGRAMACAO DA UNIDADE");
                if (ehDaUnidade) {
                    dentro = true;
                } else if (dentro && (MARCADOR.matcher(norm).find() || norm.contains("UNIDADE:"))) {
                    break;
                }
                if (dentro) paginasUnidade.add(texto);
            }
        } catch (IOException e) {
            throw new RegraNegocioException("Não foi possível ler o arquivo. Envie o PDF da LOA publicado (não escaneado).");
        }
        if (paginasUnidade.isEmpty()) {
            throw new RegraNegocioException("Não achei no arquivo a programação da unidade orçamentária " + unidade
                    + ". Confira se é o PDF da LOA do Estado e o código da unidade.");
        }
        return interpretar(inicio, paginasUnidade, unidade);
    }

    /** Interpreta o texto já extraído (separado da leitura do PDF para poder testar). */
    static Resultado interpretar(List<String> paginasIniciais, List<String> paginasUnidade, String unidade) {
        var avisos = new ArrayList<String>();
        Integer exercicio = null;
        String numeroLei = null;
        LocalDate dataLei = null;
        for (String p : paginasIniciais) {
            String n = normalizar(p).replaceAll("\\s+", " ");
            if (exercicio == null) {
                Matcher m = EXERCICIO.matcher(n);
                if (m.find()) exercicio = Integer.valueOf(m.group(1));
            }
            if (numeroLei == null) {
                Matcher m = LEI.matcher(n);
                if (m.find()) {
                    numeroLei = m.group(1);
                    int mes = MESES.indexOf(m.group(3)) + 1;
                    if (mes > 0) dataLei = LocalDate.of(Integer.parseInt(m.group(4)), mes, Integer.parseInt(m.group(2)));
                }
            }
        }

        var funcoes = new LinkedHashMap<String, String>();
        var subfuncoes = new LinkedHashMap<String, String>();
        var programas = new LinkedHashMap<String, String>();
        var acoes = new LinkedHashMap<String, String>();
        var linhas = new ArrayList<Linha>();
        String unidadeNome = null;
        BigDecimal totalUnidade = null;

        String secaoResumo = null; // PROGRAMA, FUNCAO, SUBFUNCAO ou outra
        boolean naProgramacao = false;
        String[] acaoAtual = null; // função, subfunção, programa, ação
        StringBuilder descricaoAcao = null;
        GrupoDespesa grupo = null;
        String pendente = "";
        boolean noProduto = false;

        for (String pagina : paginasUnidade) {
            for (String bruta : pagina.split("\\R")) {
                String linha = bruta.trim().replaceAll("\\s+", " ");
                String norm = normalizar(linha);
                if (linha.isEmpty() || norm.matches("\\d+") || norm.startsWith("ORCAMENTO DO ESTADO")
                        || norm.startsWith("ESFERA:") || norm.startsWith("INCLUI VALORES") || norm.startsWith("ORGAO:")
                        || norm.startsWith("VALORES EM R$") || MARCADOR.matcher(norm).find()
                        || norm.equals("ACAO GRUPO DESPESA FONTE")) {
                    continue;
                }
                Matcher mu = UNIDADE.matcher(linha);
                if (mu.matches()) {
                    unidadeNome = mu.group(2);
                    totalUnidade = valor(mu.group(3));
                    continue;
                }
                if (!naProgramacao) {
                    if (norm.startsWith("PROGRAMACAO DA UNIDADE")) {
                        naProgramacao = true;
                        continue;
                    }
                    if (norm.matches("[A-Z ]+") && !norm.contains("-")) {
                        secaoResumo = norm.trim();
                        continue;
                    }
                    Matcher mi = ITEM_RESUMO.matcher(linha);
                    if (mi.matches() && secaoResumo != null) {
                        switch (secaoResumo) {
                            case "PROGRAMA" -> programas.put(mi.group(1), mi.group(2));
                            case "FUNCAO" -> funcoes.put(mi.group(1), mi.group(2));
                            case "SUBFUNCAO" -> subfuncoes.put(mi.group(1), mi.group(2));
                            default -> { }
                        }
                    }
                    continue;
                }

                Matcher mp = PROGRAMA.matcher(linha);
                if (mp.matches()) {
                    programas.put(mp.group(1), mp.group(2));
                    continue;
                }
                Matcher ma = ACAO.matcher(linha);
                if (ma.matches()) {
                    fecharAcao(acaoAtual, descricaoAcao, acoes);
                    acaoAtual = new String[] {ma.group(1), ma.group(2), ma.group(3), ma.group(4)};
                    descricaoAcao = new StringBuilder(ma.group(5));
                    grupo = null;
                    pendente = "";
                    noProduto = false;
                    continue;
                }
                if (norm.startsWith("PRODUTO:")) {
                    fecharAcao(acaoAtual, descricaoAcao, acoes);
                    descricaoAcao = null;
                    noProduto = true;
                    pendente = "";
                    continue;
                }
                if (acaoAtual == null || noProduto) continue;

                Matcher mn = NUMERO_NO_FIM.matcher(linha);
                if (mn.matches()) {
                    String texto = (pendente + " " + mn.group(1)).trim();
                    BigDecimal v = valor(mn.group(2));
                    pendente = "";
                    GrupoDespesa g = GrupoDespesa.de(normalizar(texto));
                    Matcher mf = FONTE.matcher(texto);
                    if (g != null) {
                        grupo = g;
                        if (descricaoAcao != null) fecharAcao(acaoAtual, descricaoAcao, acoes);
                        descricaoAcao = null;
                    } else if (mf.matches() && grupo != null) {
                        linhas.add(new Linha(acaoAtual[0], acaoAtual[1], acaoAtual[2], acaoAtual[3], grupo, mf.group(1),
                                limparFonte(mf.group(2)), v));
                    } else {
                        avisos.add("Linha não reconhecida na ação " + String.join(".", acaoAtual) + ": \"" + linha + "\"");
                    }
                    continue;
                }
                String normPendente = normalizar((pendente + " " + linha).trim());
                if (descricaoAcao != null && pendente.isEmpty() && !GrupoDespesa.comecoDeAlgum(norm)
                        && !FONTE.matcher(linha).matches()) {
                    descricaoAcao.append(' ').append(linha);
                } else if (pendente.isEmpty() || GrupoDespesa.comecoDeAlgum(normPendente)
                        || FONTE.matcher(pendente).matches()) {
                    pendente = (pendente + " " + linha).trim();
                } else {
                    pendente = linha;
                }
            }
        }
        fecharAcao(acaoAtual, descricaoAcao, acoes);

        if (linhas.isEmpty()) {
            avisos.add("Nenhuma dotação foi encontrada na programação da unidade " + unidade + ".");
        }
        BigDecimal soma = linhas.stream().map(Linha::valor).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (totalUnidade != null && soma.compareTo(totalUnidade) != 0) {
            avisos.add("A soma das dotações lidas (" + soma + ") é diferente do total da unidade na lei (" + totalUnidade
                    + "). Confira as linhas antes de gravar.");
        }
        return new Resultado(exercicio, numeroLei, dataLei, unidade, unidadeNome, totalUnidade, funcoes, subfuncoes,
                programas, acoes, linhas, avisos);
    }

    private static void fecharAcao(String[] acao, StringBuilder descricao, Map<String, String> acoes) {
        if (acao != null && descricao != null) {
            acoes.put(acao[3], descricao.toString().trim().replaceAll("\\s+", " "));
        }
    }

    private static String limparFonte(String s) {
        return s.trim().replaceAll("\\s+", " ").replaceAll("\\s*-\\s*$", "");
    }

    static BigDecimal valor(String texto) {
        String t = texto.replace(".", "").replace(',', '.');
        return new BigDecimal(t);
    }

    static String normalizar(String s) {
        String semAcento = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return semAcento.toUpperCase().trim();
    }
}
