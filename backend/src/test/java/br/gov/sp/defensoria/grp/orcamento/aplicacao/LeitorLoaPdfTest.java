package br.gov.sp.defensoria.grp.orcamento.aplicacao;

import static org.assertj.core.api.Assertions.assertThat;

import br.gov.sp.defensoria.grp.orcamento.aplicacao.LeitorLoaPdf.GrupoDespesa;
import br.gov.sp.defensoria.grp.orcamento.aplicacao.LeitorLoaPdf.Linha;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Interpretação do texto das páginas 547-548 da LOA 2026 de SP (Defensoria, UO 42001). */
class LeitorLoaPdfTest {

    static String pagina(int n) throws IOException {
        try (var in = LeitorLoaPdfTest.class.getResourceAsStream("/loa/pagina-" + n + ".txt")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void leADespesaDaDefensoriaNaLoa2026() throws IOException {
        String inicio = "Orçamento do Estado 2026 Governo do Estado de São Paulo\nLEI Nº 18.387, DE 06 DE JANEIRO DE 2026\n";
        var r = LeitorLoaPdf.interpretar(List.of(inicio), List.of(pagina(547), pagina(548)), "42001");

        assertThat(r.exercicio()).isEqualTo(2026);
        assertThat(r.numeroLei()).isEqualTo("18.387");
        assertThat(r.dataLei()).isEqualTo(LocalDate.of(2026, 1, 6));
        assertThat(r.unidadeNome()).isEqualTo("DEFENSORIA PÚBLICA DO ESTADO");
        assertThat(r.totalUnidade()).isEqualByComparingTo("1860084465");
        assertThat(r.avisos()).isEmpty();
        assertThat(r.linhas()).hasSize(16);
        assertThat(r.linhas().stream().map(Linha::valor).reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo("1860084465");

        assertThat(r.subfuncoes()).containsKeys("092", "126", "128");
        assertThat(r.programas()).containsEntry("4200", "ASSISTÊNCIA JURÍDICA, INTEGRAL E GRATUITA ÀS PESSOAS VULNERÁVEIS");
        assertThat(r.acoes()).containsEntry("5795", "AÇÕES DE COMUNICAÇÃO E TRANSPARÊNCIA INSTITUCIONAL")
                .containsEntry("6288", "GESTÃO DOS RECURSOS HUMANOS DA DEFENSORIA PÚBLICA DO ESTADO DE SÃO PAULO");

        assertThat(r.linhas()).contains(
                new Linha("03", "128", "4200", "5797", GrupoDespesa.INVESTIMENTOS, "1.759.30",
                        "Recursos Vinculados - Fundo Especial De Despesa", new BigDecimal("80000")),
                new Linha("03", "092", "4200", "6288", GrupoDespesa.PESSOAL, "1.500.10",
                        "Recursos Livres - Tesouro Do Estado", new BigDecimal("153091573")),
                new Linha("03", "092", "4200", "5798", GrupoDespesa.OUTRAS_CORRENTES, "1.799.20",
                        "Recursos Vinculados - Vinculados Estaduais", new BigDecimal("70")));
    }

    @Test
    void avisaQuandoASomaNaoBateComOTotalDaUnidade() throws IOException {
        String so547 = pagina(547);
        var r = LeitorLoaPdf.interpretar(List.of(), List.of(so547), "42001");
        assertThat(r.linhas()).hasSize(4);
        assertThat(r.avisos()).anyMatch(a -> a.contains("diferente do total da unidade"));
    }

    @Test
    void sugereAFonteDoGrpPeloInicioDoCodigo() {
        var fontes = List.of(new br.gov.sp.defensoria.grp.receita.ReceitaParaOrcamento.Fonte(1L, "176.020.002", "FAJ"),
                new br.gov.sp.defensoria.grp.receita.ReceitaParaOrcamento.Fonte(2L, "276.020.002", "FAJ superávit"),
                new br.gov.sp.defensoria.grp.receita.ReceitaParaOrcamento.Fonte(3L, "150.010.001", "Tesouro"));
        assertThat(ImportacaoLoaService.sugerirFonte("1.760.20", fontes)).isEqualTo(1L);
        assertThat(ImportacaoLoaService.sugerirFonte("1.500.10", fontes)).isEqualTo(3L);
        assertThat(ImportacaoLoaService.sugerirFonte("1.799.20", fontes)).isNull();
    }
}
