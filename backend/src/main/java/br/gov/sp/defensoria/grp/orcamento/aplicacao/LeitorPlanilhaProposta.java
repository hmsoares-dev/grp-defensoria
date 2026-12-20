package br.gov.sp.defensoria.grp.orcamento.aplicacao;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * Lê a planilha Excel da POS (.xlsx ou .xls). Procura, na primeira aba que tiver, uma linha de cabeçalho com as
 * colunas da dotação — UG, função, subfunção, programa, ação (ou "programa de trabalho" 00.000.0000.0000),
 * natureza da despesa, fonte e valor — em qualquer ordem. Colunas de descrição são opcionais.
 */
public final class LeitorPlanilhaProposta {

    enum Coluna {
        UG, PROGRAMA_TRABALHO, FUNCAO, SUBFUNCAO, PROGRAMA, ACAO, NATUREZA, FONTE, VALOR,
        DESC_PROGRAMA, DESC_ACAO, DESC_NATUREZA, DESC_FONTE
    }

    public record Linha(int numero, String ugCodigo, String funcao, String subfuncao, String programa, String acao,
                        String natureza, String fonteCodigo, BigDecimal valor) {
    }

    public record Resultado(List<Linha> linhas, Map<String, String> programas, Map<String, String> acoes,
                            Map<String, String> naturezas, Map<String, String> fontes, List<String> avisos) {
    }

    private LeitorPlanilhaProposta() {
    }

    public static Resultado ler(byte[] arquivo) {
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(arquivo))) {
            for (int i = 0; i < wb.getNumberOfSheets(); i++) {
                Resultado r = lerAba(wb.getSheetAt(i));
                if (r != null) return r;
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof RegraNegocioException re) throw re;
            throw new RegraNegocioException("Não foi possível abrir a planilha. Envie um arquivo do Excel (.xlsx ou .xls).");
        }
        throw new RegraNegocioException("Não achei o cabeçalho da planilha. A planilha precisa ter as colunas UG, "
                + "Função, Subfunção, Programa, Ação (ou Programa de trabalho), Natureza, Fonte e Valor. "
                + "Baixe o modelo para ver o formato.");
    }

    private static Resultado lerAba(Sheet aba) {
        DataFormatter formato = new DataFormatter(Locale.forLanguageTag("pt-BR"));
        for (Row cab : aba) {
            if (cab.getRowNum() > 30) return null;
            Map<Coluna, Integer> colunas = cabecalho(cab, formato);
            boolean temPt = colunas.containsKey(Coluna.PROGRAMA_TRABALHO)
                    || colunas.keySet().containsAll(List.of(Coluna.FUNCAO, Coluna.SUBFUNCAO, Coluna.PROGRAMA, Coluna.ACAO));
            if (!temPt || !colunas.containsKey(Coluna.NATUREZA) || !colunas.containsKey(Coluna.FONTE)
                    || !colunas.containsKey(Coluna.VALOR)) {
                continue;
            }
            return lerLinhas(aba, cab.getRowNum(), colunas, formato);
        }
        return null;
    }

    private static Map<Coluna, Integer> cabecalho(Row linha, DataFormatter formato) {
        Map<Coluna, Integer> m = new EnumMap<>(Coluna.class);
        for (Cell c : linha) {
            String t = normalizar(formato.formatCellValue(c));
            if (t.isEmpty()) continue;
            Coluna col = switch (t) {
                case "UG", "UNIDADE GESTORA", "COD UG", "CODIGO UG" -> Coluna.UG;
                case "PROGRAMA DE TRABALHO", "FUNCIONAL PROGRAMATICA", "FUNCIONAL" -> Coluna.PROGRAMA_TRABALHO;
                case "FUNCAO" -> Coluna.FUNCAO;
                case "SUBFUNCAO" -> Coluna.SUBFUNCAO;
                case "PROGRAMA" -> Coluna.PROGRAMA;
                case "ACAO", "PROJETO ATIVIDADE", "PROJETO/ATIVIDADE" -> Coluna.ACAO;
                case "NATUREZA", "NATUREZA DA DESPESA", "NATUREZA DE DESPESA", "ELEMENTO", "ELEMENTO DE DESPESA" ->
                        Coluna.NATUREZA;
                case "FONTE", "FONTE DE RECURSO", "FONTE DE RECURSOS" -> Coluna.FONTE;
                case "VALOR", "VALOR (R$)", "VALOR R$", "POS", "PLOA", "VALOR PROPOSTO", "PROPOSTA" -> Coluna.VALOR;
                case "DESCRICAO DO PROGRAMA", "NOME DO PROGRAMA" -> Coluna.DESC_PROGRAMA;
                case "DESCRICAO DA ACAO", "NOME DA ACAO" -> Coluna.DESC_ACAO;
                case "DESCRICAO DA NATUREZA", "NOME DA NATUREZA" -> Coluna.DESC_NATUREZA;
                case "DESCRICAO DA FONTE", "NOME DA FONTE" -> Coluna.DESC_FONTE;
                default -> null;
            };
            if (col != null) m.putIfAbsent(col, c.getColumnIndex());
        }
        return m;
    }

    private static Resultado lerLinhas(Sheet aba, int linhaCabecalho, Map<Coluna, Integer> col, DataFormatter formato) {
        List<Linha> linhas = new ArrayList<>();
        List<String> avisos = new ArrayList<>();
        Map<String, String> programas = new LinkedHashMap<>();
        Map<String, String> acoes = new LinkedHashMap<>();
        Map<String, String> naturezas = new LinkedHashMap<>();
        Map<String, String> fontes = new LinkedHashMap<>();
        for (int i = linhaCabecalho + 1; i <= aba.getLastRowNum(); i++) {
            Row r = aba.getRow(i);
            if (r == null) continue;
            int numero = i + 1;
            String naturezaTexto = texto(r, col.get(Coluna.NATUREZA), formato);
            String valorTexto = texto(r, col.get(Coluna.VALOR), formato);
            if (naturezaTexto.isEmpty() && valorTexto.isEmpty()) continue;
            if (naturezaTexto.isEmpty() || normalizar(naturezaTexto).startsWith("TOTAL")
                    || normalizar(texto(r, 0, formato)).startsWith("TOTAL")) {
                continue; // linha de total ou de subtítulo
            }
            try {
                String funcao;
                String subfuncao;
                String programa;
                String acao;
                if (col.containsKey(Coluna.PROGRAMA_TRABALHO)) {
                    String[] pt = programaTrabalho(texto(r, col.get(Coluna.PROGRAMA_TRABALHO), formato));
                    funcao = pt[0];
                    subfuncao = pt[1];
                    programa = pt[2];
                    acao = pt[3];
                } else {
                    funcao = digitos(texto(r, col.get(Coluna.FUNCAO), formato), 2, "função");
                    subfuncao = digitos(texto(r, col.get(Coluna.SUBFUNCAO), formato), 3, "subfunção");
                    programa = digitos(texto(r, col.get(Coluna.PROGRAMA), formato), 4, "programa");
                    acao = digitos(texto(r, col.get(Coluna.ACAO), formato), 4, "ação");
                }
                String natureza = natureza(naturezaTexto);
                String fonte = texto(r, col.get(Coluna.FONTE), formato);
                if (fonte.isEmpty()) throw new IllegalArgumentException("fonte vazia");
                BigDecimal valor = valor(r.getCell(col.get(Coluna.VALOR)), valorTexto);
                String ug = col.containsKey(Coluna.UG) ? texto(r, col.get(Coluna.UG), formato).replaceAll("\\D", "") : null;
                linhas.add(new Linha(numero, ug == null || ug.isEmpty() ? null : ug, funcao, subfuncao, programa, acao,
                        natureza, fonte, valor));
                guardarDescricao(programas, programa, texto(r, col.get(Coluna.DESC_PROGRAMA), formato));
                guardarDescricao(acoes, acao, texto(r, col.get(Coluna.DESC_ACAO), formato));
                guardarDescricao(naturezas, natureza, texto(r, col.get(Coluna.DESC_NATUREZA), formato));
                guardarDescricao(fontes, fonte, texto(r, col.get(Coluna.DESC_FONTE), formato));
            } catch (IllegalArgumentException e) {
                avisos.add("Linha " + numero + " da planilha ignorada: " + e.getMessage() + ".");
            }
        }
        if (linhas.isEmpty()) {
            throw new RegraNegocioException("Achei o cabeçalho, mas nenhuma linha válida abaixo dele. "
                    + (avisos.isEmpty() ? "" : avisos.getFirst()));
        }
        return new Resultado(linhas, programas, acoes, naturezas, fontes, avisos);
    }

    private static void guardarDescricao(Map<String, String> m, String codigo, String descricao) {
        if (!descricao.isBlank()) m.putIfAbsent(codigo, descricao.trim());
    }

    private static String texto(Row r, Integer coluna, DataFormatter formato) {
        if (coluna == null) return "";
        Cell c = r.getCell(coluna);
        return c == null ? "" : formato.formatCellValue(c).trim();
    }

    /** "03.092.4200.6288" (ou com espaços/sem pontos: 030924200 6288). */
    static String[] programaTrabalho(String t) {
        String d = t.replaceAll("\\D", "");
        if (d.length() != 13) {
            throw new IllegalArgumentException("programa de trabalho \"" + t + "\" fora do formato 00.000.0000.0000");
        }
        return new String[] {d.substring(0, 2), d.substring(2, 5), d.substring(5, 9), d.substring(9, 13)};
    }

    /** Completa com zeros à esquerda (o Excel tira o zero de "03"). */
    static String digitos(String t, int tamanho, String nome) {
        String d = t.replaceAll("\\D", "");
        if (d.isEmpty() || d.length() > tamanho) {
            throw new IllegalArgumentException(nome + " \"" + t + "\" inválida");
        }
        return "0".repeat(tamanho - d.length()) + d;
    }

    /**
     * Natureza no formato do GRP (0.0.00.00): aceita "3.3.90.39", "339039", "33903900", "3390.39" ou só o grupo
     * ("3.3" ou "33" vira 3.3.00.00).
     */
    static String natureza(String t) {
        String d = t.replaceAll("\\D", "");
        if (d.length() == 2) d = d + "0000";
        if (d.length() == 8) d = d.substring(0, 6);
        if (d.length() != 6) {
            throw new IllegalArgumentException("natureza \"" + t + "\" fora do formato 0.0.00.00");
        }
        return d.charAt(0) + "." + d.charAt(1) + "." + d.substring(2, 4) + "." + d.substring(4, 6);
    }

    static BigDecimal valor(Cell c, String texto) {
        if (c != null && (c.getCellType() == CellType.NUMERIC
                || (c.getCellType() == CellType.FORMULA && c.getCachedFormulaResultType() == CellType.NUMERIC))) {
            return BigDecimal.valueOf(c.getNumericCellValue()).setScale(2, RoundingMode.HALF_UP);
        }
        String limpo = texto.replaceAll("[R$\\s]", "");
        if (limpo.isEmpty()) throw new IllegalArgumentException("valor vazio");
        String n = limpo.contains(",") ? limpo.replace(".", "").replace(",", ".") : limpo;
        try {
            BigDecimal v = new BigDecimal(n).setScale(2, RoundingMode.HALF_UP);
            if (v.signum() < 0) throw new IllegalArgumentException("valor negativo");
            return v;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("valor \"" + texto + "\" não é número");
        }
    }

    static String normalizar(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toUpperCase(Locale.ROOT)
                .replaceAll("\\s+", " ").trim();
    }

    /** Planilha modelo (.xlsx) com o cabeçalho, uma linha de exemplo e as instruções. */
    public static byte[] modelo() {
        try (XSSFWorkbook wb = new XSSFWorkbook(); var saida = new ByteArrayOutputStream()) {
            var negrito = wb.createCellStyle();
            var fonte = wb.createFont();
            fonte.setBold(true);
            negrito.setFont(fonte);
            var moeda = wb.createCellStyle();
            moeda.setDataFormat(wb.createDataFormat().getFormat("#,##0.00"));
            var texto = wb.createCellStyle();
            texto.setDataFormat(wb.createDataFormat().getFormat("@"));

            Sheet aba = wb.createSheet("POS");
            String[] cab = {"UG", "Função", "Subfunção", "Programa", "Ação", "Natureza da despesa", "Fonte", "Valor",
                    "Descrição da ação", "Descrição da natureza"};
            Row r0 = aba.createRow(0);
            for (int i = 0; i < cab.length; i++) {
                Cell c = r0.createCell(i);
                c.setCellValue(cab[i]);
                c.setCellStyle(negrito);
            }
            String[] ex = {"420101", "03", "092", "4200", "6288", "3.1.90.11", "001.001.001"};
            Row r1 = aba.createRow(1);
            for (int i = 0; i < ex.length; i++) {
                Cell c = r1.createCell(i);
                c.setCellStyle(texto);
                c.setCellValue(ex[i]);
            }
            Cell v = r1.createCell(7);
            v.setCellValue(1000000.00);
            v.setCellStyle(moeda);
            r1.createCell(8).setCellValue("GESTÃO DOS RECURSOS HUMANOS (exemplo: apague esta linha)");
            r1.createCell(9).setCellValue("VENCIMENTOS E VANTAGENS FIXAS - PESSOAL CIVIL");
            for (int i = 0; i < cab.length; i++) aba.setColumnWidth(i, i >= 8 ? 50 * 256 : 18 * 256);
            for (int i = 0; i < 7; i++) aba.setDefaultColumnStyle(i, texto);

            Sheet ajuda = wb.createSheet("Instruções");
            String[] linhas = {
                "Como preencher a planilha da POS",
                "Uma linha por dotação: UG + função + subfunção + programa + ação + natureza + fonte, com o valor proposto.",
                "UG: código da Unidade Gestora (ex.: 420101). Se ficar vazia, o GRP usa a UG escolhida na importação.",
                "Em vez de Função/Subfunção/Programa/Ação, pode usar uma coluna \"Programa de trabalho\" no formato 03.092.4200.6288.",
                "Natureza: 3.3.90.39, 339039 ou só o grupo (3.3). Fonte: o código da fonte no GRP (ex.: 001.001.001) ou o da LOA (ex.: 1.500.10).",
                "Valor em reais, sem R$. As colunas de descrição são opcionais e servem para cadastrar códigos novos.",
                "Antes de gravar, o GRP mostra tudo o que leu para você conferir e corrigir."
            };
            for (int i = 0; i < linhas.length; i++) {
                Cell c = ajuda.createRow(i).createCell(0);
                c.setCellValue(linhas[i]);
                if (i == 0) c.setCellStyle(negrito);
            }
            ajuda.setColumnWidth(0, 120 * 256);
            wb.write(saida);
            return saida.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
