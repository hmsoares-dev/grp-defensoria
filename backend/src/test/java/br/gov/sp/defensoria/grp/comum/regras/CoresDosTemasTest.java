package br.gov.sp.defensoria.grp.comum.regras;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import org.junit.jupiter.api.Test;

/** As cores iniciais dos temas respeitam o contraste que o GRP exige de quem as troca. */
class CoresDosTemasTest {

    @Test
    void coresIniciaisTemOContrasteMinimo() {
        for (TemaTela tema : List.of(TemaTela.ESCURO, TemaTela.ALTO_CONTRASTE)) {
            assertThat(tema.cores()).hasSize(PapelCor.values().length);
            for (RegraSistema a : tema.cores()) {
                for (RegraSistema b : tema.cores()) {
                    double minimo = a.cor().papel().contrasteMinimo(b.cor().papel(), tema);
                    assertThat(PapelCor.contraste(a.padrao(), b.padrao())).as("%s sobre %s", a, b)
                            .isGreaterThanOrEqualTo(minimo);
                }
            }
        }
    }

    @Test
    void contasDeContraste() {
        assertThat(PapelCor.contraste("#000000", "#FFFFFF")).isEqualTo(21, within(0.01));
        assertThat(PapelCor.contraste("#767676", "#FFFFFF")).isEqualTo(4.54, within(0.01));
    }
}
