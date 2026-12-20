package br.gov.sp.defensoria.grp.obras.aplicacao;

import br.gov.sp.defensoria.grp.obras.aplicacao.MedicaoService.Boletim;
import br.gov.sp.defensoria.grp.obras.aplicacao.MedicaoService.Linha;
import br.gov.sp.defensoria.grp.obras.dominio.ItemPlanilha;
import br.gov.sp.defensoria.grp.obras.dominio.Medicao;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/** Boletim de medição em Excel: cabeçalho da obra e, por item, contratado, anterior, nesta, acumulado e saldo. */
final class BoletimMedicaoXlsx {

    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final String[] COLUNAS = {"Etapa", "Código", "Descrição", "Unidade", "Quantidade contratada",
            "Preço unitário", "Medido anterior", "Medido nesta", "Medido acumulado", "Saldo",
            "Valor nesta medição", "Valor acumulado"};

    private BoletimMedicaoXlsx() {
    }

    static byte[] gerar(Boletim b, String titulo) {
        Medicao m = b.resumo().medicao();
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet aba = wb.createSheet("Medição " + m.getNumero());
            Font negrito = wb.createFont();
            negrito.setBold(true);
            CellStyle forte = wb.createCellStyle();
            forte.setFont(negrito);
            CellStyle numero = wb.createCellStyle();
            numero.setDataFormat(wb.createDataFormat().getFormat("#,##0.00"));
            CellStyle numeroForte = wb.createCellStyle();
            numeroForte.cloneStyleFrom(numero);
            numeroForte.setFont(negrito);

            int n = 0;
            texto(aba.createRow(n++), 0, "Boletim de medição nº " + m.getNumero(), forte);
            texto(aba.createRow(n++), 0, titulo, null);
            texto(aba.createRow(n++), 0, "Período: " + DATA.format(m.getPeriodoInicio()) + " a "
                    + DATA.format(m.getPeriodoFim()) + "   Situação: "
                    + (m.aprovada() ? "aprovada por " + m.getAprovadaPor() : "rascunho"), null);
            if (m.getObservacao() != null) {
                texto(aba.createRow(n++), 0, "Observação: " + m.getObservacao(), null);
            }
            n++;
            Row cab = aba.createRow(n++);
            for (int i = 0; i < COLUNAS.length; i++) {
                texto(cab, i, COLUNAS[i], forte);
            }
            int primeira = n;
            for (Linha l : b.linhas()) {
                ItemPlanilha.Linha p = l.item().linha();
                Row r = aba.createRow(n++);
                texto(r, 0, p.etapa(), null);
                texto(r, 1, p.codigo(), null);
                texto(r, 2, p.descricao(), null);
                texto(r, 3, p.unidade(), null);
                BigDecimal[] v = {p.quantidade(), p.precoUnitario(), l.anterior(), l.nesta(), l.acumulado(), l.saldo(),
                        l.valorNesta(), l.valorAcumulado()};
                for (int i = 0; i < v.length; i++) {
                    Cell c = r.createCell(4 + i);
                    c.setCellValue(v[i].doubleValue());
                    c.setCellStyle(numero);
                }
            }
            Row tot = aba.createRow(n++);
            texto(tot, 2, "Total", forte);
            if (n - 1 > primeira) {
                for (int col : new int[] {10, 11}) {
                    String letra = String.valueOf((char) ('A' + col));
                    Cell c = tot.createCell(col);
                    c.setCellFormula("SUM(" + letra + (primeira + 1) + ":" + letra + (n - 1) + ")");
                    c.setCellStyle(numeroForte);
                }
            }
            n++;
            texto(aba.createRow(n++), 0, "Valor contratado (planilha): " + moeda(b.valorContratado())
                    + "   Acumulado medido: " + moeda(b.resumo().valorAcumulado()) + " ("
                    + b.resumo().percentualAcumulado().toPlainString().replace('.', ',') + "%)", null);
            n += 2;
            texto(aba.createRow(n++), 0, "Fiscal do contrato: ______________________________", null);
            n++;
            texto(aba.createRow(n), 0, "Gestor do contrato: ______________________________", null);

            int[] larguras = {24, 12, 50, 9, 14, 13, 13, 13, 13, 13, 16, 16};
            for (int i = 0; i < larguras.length; i++) {
                aba.setColumnWidth(i, larguras[i] * 256);
            }
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String moeda(BigDecimal v) {
        return java.text.NumberFormat.getCurrencyInstance(java.util.Locale.forLanguageTag("pt-BR")).format(v);
    }

    private static void texto(Row r, int col, String valor, CellStyle estilo) {
        Cell c = r.createCell(col);
        c.setCellValue(valor);
        if (estilo != null) {
            c.setCellStyle(estilo);
        }
    }
}
