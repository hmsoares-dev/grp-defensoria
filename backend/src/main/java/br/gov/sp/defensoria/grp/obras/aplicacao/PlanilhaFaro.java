package br.gov.sp.defensoria.grp.obras.aplicacao;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.obras.dominio.ItemPlanilha.Linha;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/**
 * Planilha orçamentária contratada no leiaute do FARO (TCE-SP, "Leiaute do orçamento contratado" V4):
 * 13 colunas, nesta ordem — Fonte, Data-base, Etapa, Sub-etapa, Código do item, Descrição, Unidade de medida,
 * Quantidade, Custo unitário, Custo total, BDI, Preço unitário e Preço total.
 *
 * <p>Lê a planilha do Excel enviada pela contratada (achando o cabeçalho, em qualquer ordem) e gera a planilha
 * para o FARO, sempre na ordem do leiaute.
 */
public final class PlanilhaFaro {

    /** Colunas do leiaute, na ordem do FARO, com o título usado na planilha gerada. */
    enum Coluna {
        FONTE("Fonte"), DATA_BASE("Data-base"), ETAPA("Etapa"), SUBETAPA("Sub-etapa"), CODIGO("Código do item"),
        DESCRICAO("Descrição"), UNIDADE("Unidade de medida"), QUANTIDADE("Quantidade"),
        CUSTO_UNITARIO("Custo unitário"), CUSTO_TOTAL("Custo total"), BDI("BDI"), PRECO_UNITARIO("Preço unitário"),
        PRECO_TOTAL("Preço total");

        final String titulo;

        Coluna(String titulo) {
            this.titulo = titulo;
        }
    }

    public record Resultado(List<Linha> linhas, List<String> avisos) {
    }

    private static final int MAX_ERROS = 15;
    private static final BigDecimal TOLERANCIA = new BigDecimal("0.05");
    private static final BigDecimal CEM = new BigDecimal("100");
    private static final Pattern DATA_BASE = Pattern.compile("^(\\d{4})\\s*[/.-]\\s*(\\d{1,2})$");
    private static final Pattern DATA_BASE_INVERTIDA = Pattern.compile("^(\\d{1,2})\\s*[/.-]\\s*(\\d{4})$");
    private static final Pattern MILHAR = Pattern.compile("^-?\\d{1,3}(\\.\\d{3})+$");

    private PlanilhaFaro() {
    }

    // ---------- Leitura ----------

    public static Resultado ler(byte[] arquivo) {
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(arquivo))) {
            for (int i = 0; i < wb.getNumberOfSheets(); i++) {
                Resultado r = lerAba(wb.getSheetAt(i));
                if (r != null) {
                    return r;
                }
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof RegraNegocioException re) {
                throw re;
            }
            throw new RegraNegocioException("Não foi possível abrir a planilha. Envie um arquivo do Excel (.xlsx ou .xls).");
        }
        throw new RegraNegocioException("Não achei o cabeçalho do leiaute do FARO. A planilha precisa ter as 13 colunas: "
                + "Fonte, Data-base, Etapa, Sub-etapa, Código do item, Descrição, Unidade de medida, Quantidade, "
                + "Custo unitário, Custo total, BDI, Preço unitário e Preço total. Baixe o modelo para ver o formato.");
    }

    private static Resultado lerAba(Sheet aba) {
        DataFormatter formato = new DataFormatter(Locale.forLanguageTag("pt-BR"));
        for (Row cab : aba) {
            if (cab.getRowNum() > 30) {
                return null;
            }
            Map<Coluna, Integer> colunas = cabecalho(cab, formato);
            if (colunas.size() == Coluna.values().length) {
                return lerLinhas(aba, cab.getRowNum(), colunas, formato);
            }
        }
        return null;
    }

    static String normalizar(String s) {
        String t = Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return t.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
    }

    private static Coluna coluna(String titulo) {
        String t = normalizar(titulo);
        if (t.equals("fonte")) return Coluna.FONTE;
        if (t.equals("data base") || t.equals("database")) return Coluna.DATA_BASE;
        if (t.equals("etapa")) return Coluna.ETAPA;
        if (t.equals("sub etapa") || t.equals("subetapa")) return Coluna.SUBETAPA;
        if (t.startsWith("codigo")) return Coluna.CODIGO;
        if (t.startsWith("descricao")) return Coluna.DESCRICAO;
        if (t.startsWith("unidade")) return Coluna.UNIDADE;
        if (t.startsWith("quantidade") || t.equals("qtde") || t.equals("qtd")) return Coluna.QUANTIDADE;
        if (t.startsWith("custo unitario")) return Coluna.CUSTO_UNITARIO;
        if (t.startsWith("custo total")) return Coluna.CUSTO_TOTAL;
        if (t.startsWith("bdi")) return Coluna.BDI;
        if (t.startsWith("preco unitario")) return Coluna.PRECO_UNITARIO;
        if (t.startsWith("preco total")) return Coluna.PRECO_TOTAL;
        return null;
    }

    private static Map<Coluna, Integer> cabecalho(Row linha, DataFormatter formato) {
        Map<Coluna, Integer> m = new EnumMap<>(Coluna.class);
        for (Cell c : linha) {
            Coluna col = coluna(formato.formatCellValue(c));
            if (col != null) {
                m.putIfAbsent(col, c.getColumnIndex());
            }
        }
        return m;
    }

    private static Resultado lerLinhas(Sheet aba, int linhaCabecalho, Map<Coluna, Integer> colunas,
                                       DataFormatter formato) {
        List<Linha> linhas = new ArrayList<>();
        List<String> erros = new ArrayList<>();
        int totalErros = 0;
        for (Row r : aba) {
            if (r.getRowNum() <= linhaCabecalho || vazia(r, colunas, formato)) {
                continue;
            }
            int numero = r.getRowNum() + 1;
            List<String> e = new ArrayList<>();
            Linha l = new Linha(
                    texto(r, colunas, Coluna.FONTE, 20, formato, e),
                    dataBase(celula(r, colunas, Coluna.DATA_BASE), formato, e),
                    texto(r, colunas, Coluna.ETAPA, 100, formato, e),
                    texto(r, colunas, Coluna.SUBETAPA, 100, formato, e),
                    texto(r, colunas, Coluna.CODIGO, 20, formato, e),
                    texto(r, colunas, Coluna.DESCRICAO, 1000, formato, e),
                    texto(r, colunas, Coluna.UNIDADE, 20, formato, e),
                    numero(r, colunas, Coluna.QUANTIDADE, formato, e),
                    numero(r, colunas, Coluna.CUSTO_UNITARIO, formato, e),
                    numero(r, colunas, Coluna.CUSTO_TOTAL, formato, e),
                    numero(r, colunas, Coluna.BDI, formato, e),
                    numero(r, colunas, Coluna.PRECO_UNITARIO, formato, e),
                    numero(r, colunas, Coluna.PRECO_TOTAL, formato, e));
            if (e.isEmpty()) {
                linhas.add(l);
            } else {
                totalErros += e.size();
                for (String msg : e) {
                    if (erros.size() < MAX_ERROS) {
                        erros.add("Linha " + numero + ": " + msg);
                    }
                }
            }
        }
        if (!erros.isEmpty()) {
            String mais = totalErros > erros.size() ? " (e mais " + (totalErros - erros.size()) + " problema(s))" : "";
            throw new RegraNegocioException("A planilha tem dados fora do leiaute do FARO" + mais + ". "
                    + String.join(" ", erros));
        }
        if (linhas.isEmpty()) {
            throw new RegraNegocioException("A planilha não tem itens abaixo do cabeçalho.");
        }
        return new Resultado(linhas, conferir(linhas));
    }

    private static Cell celula(Row r, Map<Coluna, Integer> colunas, Coluna c) {
        return r.getCell(colunas.get(c));
    }

    private static boolean vazia(Row r, Map<Coluna, Integer> colunas, DataFormatter formato) {
        for (Integer i : colunas.values()) {
            Cell c = r.getCell(i);
            if (c != null && !formato.formatCellValue(c).isBlank()) {
                return false;
            }
        }
        return true;
    }

    private static String texto(Row r, Map<Coluna, Integer> colunas, Coluna c, int max, DataFormatter formato,
                                List<String> erros) {
        Cell cel = celula(r, colunas, c);
        String v = cel == null ? "" : formato.formatCellValue(cel).replaceAll("\\s+", " ").trim();
        if (v.isEmpty()) {
            erros.add(c.titulo + " em branco.");
            return null;
        }
        if (v.length() > max) {
            erros.add(c.titulo + " com mais de " + max + " caracteres.");
            return null;
        }
        return v;
    }

    /** Data-base no formato AAAA/MM; aceita também MM/AAAA e células de data do Excel. */
    static String dataBase(Cell cel, DataFormatter formato, List<String> erros) {
        if (cel != null && cel.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cel)) {
            LocalDate d = cel.getDateCellValue().toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
            return "%04d/%02d".formatted(d.getYear(), d.getMonthValue());
        }
        String v = cel == null ? "" : formato.formatCellValue(cel).trim();
        Matcher m = DATA_BASE.matcher(v);
        Matcher inv = DATA_BASE_INVERTIDA.matcher(v);
        int ano;
        int mes;
        if (m.matches()) {
            ano = Integer.parseInt(m.group(1));
            mes = Integer.parseInt(m.group(2));
        } else if (inv.matches()) {
            ano = Integer.parseInt(inv.group(2));
            mes = Integer.parseInt(inv.group(1));
        } else {
            erros.add("Data-base \"" + v + "\" fora do formato AAAA/MM (ex.: 2026/03).");
            return null;
        }
        if (mes < 1 || mes > 12 || ano < 1990 || ano > 2100) {
            erros.add("Data-base \"" + v + "\" inválida.");
            return null;
        }
        return "%04d/%02d".formatted(ano, mes);
    }

    private static BigDecimal numero(Row r, Map<Coluna, Integer> colunas, Coluna c, DataFormatter formato,
                                     List<String> erros) {
        Cell cel = celula(r, colunas, c);
        BigDecimal v;
        if (cel != null && cel.getCellType() == CellType.NUMERIC) {
            v = BigDecimal.valueOf(cel.getNumericCellValue());
        } else if (cel != null && cel.getCellType() == CellType.FORMULA
                && cel.getCachedFormulaResultType() == CellType.NUMERIC) {
            v = BigDecimal.valueOf(cel.getNumericCellValue());
        } else {
            v = lerNumero(cel == null ? "" : formato.formatCellValue(cel));
        }
        if (v == null) {
            erros.add(c.titulo + " não é um número.");
            return null;
        }
        if (v.signum() < 0) {
            erros.add(c.titulo + " negativo.");
            return null;
        }
        // O FARO aceita no máximo duas casas decimais; o Excel guarda o valor "cheio" das fórmulas.
        return v.setScale(2, RoundingMode.HALF_UP);
    }

    /** "1.234,56", "1234,56", "1234.56", "1.234", "15%" → número. */
    static BigDecimal lerNumero(String texto) {
        String t = texto == null ? "" : texto.replace("R$", "").replace("%", "").replace("\u00a0", "").replace(" ", "").trim();
        if (t.isEmpty()) {
            return null;
        }
        if (t.contains(",")) {
            t = t.replace(".", "").replace(",", ".");
        } else if (MILHAR.matcher(t).matches()) {
            t = t.replace(".", "");
        }
        try {
            return new BigDecimal(t);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Conferências de conta (avisos, não impedem a importação): totais e preço com BDI. */
    static List<String> conferir(List<Linha> linhas) {
        List<Integer> custo = new ArrayList<>();
        List<Integer> preco = new ArrayList<>();
        List<Integer> bdi = new ArrayList<>();
        for (int i = 0; i < linhas.size(); i++) {
            Linha l = linhas.get(i);
            if (difere(l.custoTotal(), l.quantidade().multiply(l.custoUnitario()))) {
                custo.add(i + 1);
            }
            if (difere(l.precoTotal(), l.quantidade().multiply(l.precoUnitario()))) {
                preco.add(i + 1);
            }
            BigDecimal comBdi = l.custoUnitario().multiply(BigDecimal.ONE.add(l.bdi().divide(CEM, 6, RoundingMode.HALF_UP)));
            if (difere(l.precoUnitario(), comBdi)) {
                bdi.add(i + 1);
            }
        }
        List<String> avisos = new ArrayList<>();
        if (!custo.isEmpty()) {
            avisos.add(custo.size() + " item(ns) com custo total diferente de quantidade × custo unitário (itens "
                    + lista(custo) + ").");
        }
        if (!preco.isEmpty()) {
            avisos.add(preco.size() + " item(ns) com preço total diferente de quantidade × preço unitário (itens "
                    + lista(preco) + ").");
        }
        if (!bdi.isEmpty()) {
            avisos.add(bdi.size() + " item(ns) com preço unitário diferente de custo unitário + BDI (itens "
                    + lista(bdi) + ").");
        }
        return avisos;
    }

    private static boolean difere(BigDecimal informado, BigDecimal calculado) {
        return informado.subtract(calculado.setScale(2, RoundingMode.HALF_UP)).abs().compareTo(TOLERANCIA) > 0;
    }

    private static String lista(List<Integer> itens) {
        List<String> s = itens.stream().limit(10).map(String::valueOf).toList();
        return String.join(", ", s) + (itens.size() > 10 ? "…" : "");
    }

    // ---------- Geração ----------

    /** Planilha no leiaute do FARO; sem linhas, serve de modelo para a contratada preencher. */
    public static byte[] gerar(List<Linha> linhas) {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet aba = wb.createSheet("Orçamento contratado");
            Font negrito = wb.createFont();
            negrito.setBold(true);
            CellStyle titulo = wb.createCellStyle();
            titulo.setFont(negrito);
            CellStyle numero = wb.createCellStyle();
            numero.setDataFormat(wb.createDataFormat().getFormat("#,##0.00"));
            CellStyle texto = wb.createCellStyle();
            texto.setDataFormat(wb.createDataFormat().getFormat("@"));

            Row cab = aba.createRow(0);
            for (Coluna c : Coluna.values()) {
                Cell cel = cab.createCell(c.ordinal());
                cel.setCellValue(c.titulo);
                cel.setCellStyle(titulo);
            }
            int n = 1;
            for (Linha l : linhas) {
                Row r = aba.createRow(n++);
                String[] textos = {l.fonte(), l.dataBase(), l.etapa(), l.subetapa(), l.codigo(), l.descricao(), l.unidade()};
                for (int i = 0; i < textos.length; i++) {
                    Cell cel = r.createCell(i);
                    cel.setCellValue(textos[i]);
                    cel.setCellStyle(texto);
                }
                BigDecimal[] numeros = {l.quantidade(), l.custoUnitario(), l.custoTotal(), l.bdi(), l.precoUnitario(),
                        l.precoTotal()};
                for (int i = 0; i < numeros.length; i++) {
                    Cell cel = r.createCell(textos.length + i);
                    cel.setCellValue(numeros[i].doubleValue());
                    cel.setCellStyle(numero);
                }
            }
            int[] larguras = {12, 10, 30, 30, 14, 60, 10, 12, 14, 16, 8, 14, 16};
            for (int i = 0; i < larguras.length; i++) {
                aba.setColumnWidth(i, larguras[i] * 256);
            }
            aba.createFreezePane(0, 1);
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
