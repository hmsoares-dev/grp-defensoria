package br.gov.sp.defensoria.grp.comum.copia;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** Horário da cópia e prazo de guarda. */
class CopiasDeSegurancaTest {

    private static final LocalDate HOJE = LocalDate.of(2026, 12, 28);

    private static CopiaSeguranca de(String dia) {
        var hora = LocalDate.parse(dia).atTime(18, 0).atZone(ZoneId.systemDefault()).toInstant();
        return new CopiaSeguranca(1L, hora, hora, true, "sistema", dia, 1L, "", null, null, null, null);
    }

    private static List<String> saem(int dias, int meses, String... copias) {
        return CopiasDeSeguranca.vencidas(Stream.of(copias).map(CopiasDeSegurancaTest::de).toList(), HOJE, dias, meses)
                .stream().map(CopiaSeguranca::arquivo).toList();
    }

    @Test
    void oHorarioQueValeEOUltimoQueJaPassou() {
        LocalDateTime dezoito = HOJE.atTime(18, 0);
        assertThat(CopiasDeSeguranca.ultimoHorario(HOJE.atTime(18, 0), 18)).isEqualTo(dezoito);
        assertThat(CopiasDeSeguranca.ultimoHorario(HOJE.atTime(23, 59), 18)).isEqualTo(dezoito);
        assertThat(CopiasDeSeguranca.ultimoHorario(HOJE.atTime(9, 0), 18)).isEqualTo(dezoito.minusDays(1));
    }

    @Test
    void depoisDoPrazoFicaSoAUltimaDeCadaMes() {
        assertThat(saem(30, 12, "2026-12-28", "2026-12-27", "2026-12-26", "2026-11-28", "2026-11-27", "2026-10-31", "2026-10-30"))
                .containsExactly("2026-11-27", "2026-10-30");
    }

    @Test
    void depoisDosMesesSaiTambemAUltimaDoMes() {
        assertThat(saem(30, 1, "2026-12-28", "2026-12-27", "2026-12-26", "2026-11-20", "2026-10-31"))
                .containsExactly("2026-10-31");
    }

    @Test
    void asTresMaisRecentesFicamMesmoVelhas() {
        assertThat(saem(7, 0, "2020-01-04", "2020-01-03", "2020-01-02", "2020-01-01")).containsExactly("2020-01-01");
    }
}
