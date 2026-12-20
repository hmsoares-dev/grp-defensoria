package br.gov.sp.defensoria.grp.orcamento.aplicacao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

public class LeitorPlanilhaPropostaTest {

    /** Planilha com título, cabeçalho na linha 3 e linhas com formatos variados. */
    public static byte[] planilha(Object[]... linhas) throws IOException {
        try (var wb = new XSSFWorkbook(); var saida = new ByteArrayOutputStream()) {
            var aba = wb.createSheet("Proposta");
            for (int i = 0; i < linhas.length; i++) {
                var r = aba.createRow(i);
                for (int j = 0; j < linhas[i].length; j++) {
                    Object v = linhas[i][j];
                    if (v instanceof Number n) r.createCell(j).setCellValue(n.doubleValue());
                    else if (v != null) r.createCell(j).setCellValue(v.toString());
                }
            }
            wb.write(saida);
            return saida.toByteArray();
        }
    }

    @Test
    void leColunasEmQualquerOrdemENormalizaCodigos() throws IOException {
        byte[] x = planilha(
                new Object[] {"Proposta Orçamentária Setorial 2028"},
                new Object[] {},
                new Object[] {"Natureza da Despesa", "Programa de trabalho", "Fonte", "UG", "Valor (R$)", "Descrição da ação"},
                new Object[] {"339039", "03.092.4200.6288", "001.001.001", 420101, 1500000.5, "GESTÃO DE RH"},
                new Object[] {"3.1", "03 092 4200 6288", "1.500.10", "", "2.000,00", null},
                new Object[] {"4.4.90.52", "3.92.4200", "001.001.001", "420101", 10, null},
                new Object[] {"TOTAL", null, null, null, 1502010.5, null});
        var r = LeitorPlanilhaProposta.ler(x);
        assertThat(r.linhas()).hasSize(2);
        var l1 = r.linhas().get(0);
        assertThat(l1).isEqualTo(new LeitorPlanilhaProposta.Linha(4, "420101", "03", "092", "4200", "6288", "3.3.90.39",
                "001.001.001", new BigDecimal("1500000.50")));
        assertThat(r.linhas().get(1).natureza()).isEqualTo("3.1.00.00");
        assertThat(r.linhas().get(1).ugCodigo()).isNull();
        assertThat(r.linhas().get(1).valor()).isEqualByComparingTo("2000");
        assertThat(r.acoes()).containsEntry("6288", "GESTÃO DE RH");
        assertThat(r.avisos()).singleElement().asString().contains("Linha 6").contains("programa de trabalho");
    }

    @Test
    void aceitaColunasSeparadasEZerosPerdidosPeloExcel() throws IOException {
        byte[] x = planilha(
                new Object[] {"UG", "Função", "Subfunção", "Programa", "Ação", "Natureza", "Fonte", "Valor"},
                new Object[] {420031, 3, 92, 4200, 5797, "33903900", "001.001.001", 80000});
        var l = LeitorPlanilhaProposta.ler(x).linhas().getFirst();
        assertThat(l.funcao()).isEqualTo("03");
        assertThat(l.subfuncao()).isEqualTo("092");
        assertThat(l.natureza()).isEqualTo("3.3.90.39");
        assertThat(l.ugCodigo()).isEqualTo("420031");
    }

    @Test
    void recusaPlanilhaSemCabecalhoEArquivoQueNaoEPlanilha() throws IOException {
        assertThatThrownBy(() -> LeitorPlanilhaProposta.ler(planilha(new Object[] {"a", "b"})))
                .isInstanceOf(RegraNegocioException.class).hasMessageContaining("cabeçalho");
        assertThatThrownBy(() -> LeitorPlanilhaProposta.ler("texto".getBytes()))
                .isInstanceOf(RegraNegocioException.class).hasMessageContaining("Excel");
    }

    @Test
    void oModeloEhLidoPeloProprioLeitor() {
        var r = LeitorPlanilhaProposta.ler(LeitorPlanilhaProposta.modelo());
        assertThat(r.linhas()).singleElement().satisfies(l -> {
            assertThat(l.ugCodigo()).isEqualTo("420101");
            assertThat(l.natureza()).isEqualTo("3.1.90.11");
            assertThat(l.valor()).isEqualByComparingTo("1000000");
        });
    }
}
