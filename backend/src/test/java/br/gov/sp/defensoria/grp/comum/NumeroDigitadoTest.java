package br.gov.sp.defensoria.grp.comum;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class NumeroDigitadoTest {

    @ParameterizedTest
    @CsvSource(delimiter = ';', value = {"1.234,56;1234.56", "1234,56;1234.56", "1234.56;1234.56", "1.500;1500", "R$ 10,00;10",
            "15%;15", "0.500;0.5", "-3,5;-3.5", "1.234.567;1234567", "12;12"})
    void le(String texto, String esperado) {
        assertThat(NumeroDigitado.ler(texto)).isEqualByComparingTo(esperado);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "abc", "12.34,56", "12,3.4", "1..234", "1,2,3"})
    void recusa(String texto) {
        assertThat(NumeroDigitado.ler(texto)).isNull();
    }
}
