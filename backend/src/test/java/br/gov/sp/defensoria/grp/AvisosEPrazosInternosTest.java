package br.gov.sp.defensoria.grp;

import static org.assertj.core.api.Assertions.assertThat;

import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.contratos.dominio.AlertaVencimento;
import br.gov.sp.defensoria.grp.contratos.dominio.FaixasVencimento;
import br.gov.sp.defensoria.grp.frota.dominio.TipoAtestado;
import java.time.LocalDate;
import java.util.function.ToIntBiFunction;
import java.util.function.ToIntFunction;
import org.junit.jupiter.api.Test;

/** Avisos e prazos internos: com os valores iniciais das regras, tudo fica como era quando estavam no código. */
class AvisosEPrazosInternosTest {

    private static final ToIntFunction<RegraSistema> INICIAL = r -> Integer.parseInt(r.padrao());

    @Test
    void faixasDeVencimentoIniciaisSaoAsDeAntes() {
        for (FaixasVencimento f : new FaixasVencimento[] {FaixasVencimento.deContratos(INICIAL),
                FaixasVencimento.deGarantias(INICIAL), FaixasVencimento.deAtas(INICIAL)}) {
            assertThat(f).isEqualTo(new FaixasVencimento(30, 75, 120, 150));
            assertThat(f.alerta(true, -1)).isEqualTo(AlertaVencimento.VENCIDO);
            assertThat(f.alerta(true, 0)).isEqualTo(AlertaVencimento.FAIXA_1);
            assertThat(f.alerta(true, 30)).isEqualTo(AlertaVencimento.FAIXA_1);
            assertThat(f.alerta(true, 31)).isEqualTo(AlertaVencimento.FAIXA_2);
            assertThat(f.alerta(true, 76)).isEqualTo(AlertaVencimento.FAIXA_3);
            assertThat(f.alerta(true, 121)).isEqualTo(AlertaVencimento.FAIXA_4);
            assertThat(f.alerta(true, 151)).isNull();
            assertThat(f.alerta(false, 10)).isNull();
        }
    }

    @Test
    void faixaComONumeroDaAnteriorNaoEUsada() {
        FaixasVencimento f = new FaixasVencimento(30, 30, 90, 90);
        assertThat(f.alerta(true, 31)).isEqualTo(AlertaVencimento.FAIXA_3);
        assertThat(f.alerta(true, 91)).isNull();
    }

    @Test
    void prazoDoAtestadoSegueARegraDoDiaEmQueOPeriodoComeca() {
        ToIntBiFunction<RegraSistema, LocalDate> inicial = (r, d) -> Integer.parseInt(r.padrao());
        assertThat(TipoAtestado.LOCACAO.competencia(2026, 12, null, inicial).prazo()).isEqualTo("2027-01-10");
        assertThat(TipoAtestado.APLICATIVO.competencia(2026, 10, 0, inicial).prazo()).isEqualTo("2026-11-10");
        assertThat(TipoAtestado.COMBUSTIVEL.competencia(2026, 2, 1, inicial).prazo()).isEqualTo("2026-02-20");
        assertThat(TipoAtestado.COMBUSTIVEL.competencia(2026, 2, 2, inicial).prazo()).isEqualTo("2026-03-05");

        // regra que muda em 10/02/2027: fevereiro continua com a anterior, a 2ª quinzena e março já usam a nova
        ToIntBiFunction<RegraSistema, LocalDate> muda = (r, d) -> d.isBefore(LocalDate.of(2027, 2, 10)) ? 10 : 8;
        assertThat(TipoAtestado.LOCACAO.competencia(2027, 2, null, muda).prazo()).isEqualTo("2027-03-10");
        assertThat(TipoAtestado.COMBUSTIVEL.competencia(2027, 2, 2, muda).prazo()).isEqualTo("2027-03-08");
        assertThat(TipoAtestado.LOCACAO.competencia(2027, 3, null, muda).prazo()).isEqualTo("2027-04-08");
    }
}
