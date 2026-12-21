package br.gov.sp.defensoria.grp.contratos.fiscalizacao;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.MonthDay;
import java.util.Set;

/**
 * Contagem de prazos em dias úteis (Lei 14.133/2021, art. 183: exclui o dia do começo e inclui o do vencimento;
 * se terminar em dia sem expediente, passa para o primeiro dia útil seguinte).
 * <p>
 * Considera sábados, domingos, feriados nacionais, o feriado estadual de 9 de julho, o aniversário da cidade de
 * São Paulo (25/1) e os dias móveis (Carnaval, Sexta-feira Santa e Corpus Christi). Pontos facultativos
 * decretados no ano não entram: o prazo calculado é uma referência e pode ser ajustado na tela.
 */
final class DiasUteis {

    private static final Set<MonthDay> FIXOS = Set.of(
            MonthDay.of(1, 1), MonthDay.of(1, 25), MonthDay.of(4, 21), MonthDay.of(5, 1), MonthDay.of(7, 9),
            MonthDay.of(9, 7), MonthDay.of(10, 12), MonthDay.of(11, 2), MonthDay.of(11, 15), MonthDay.of(11, 20),
            MonthDay.of(12, 25));

    private DiasUteis() {
    }

    static boolean util(LocalDate d) {
        if (d.getDayOfWeek() == DayOfWeek.SATURDAY || d.getDayOfWeek() == DayOfWeek.SUNDAY) {
            return false;
        }
        if (FIXOS.contains(MonthDay.from(d))) {
            return false;
        }
        LocalDate pascoa = pascoa(d.getYear());
        return !(d.equals(pascoa.minusDays(48)) || d.equals(pascoa.minusDays(47)) || d.equals(pascoa.minusDays(2))
                || d.equals(pascoa.plusDays(60)));
    }

    /** Data final do prazo de {@code dias} dias úteis contado a partir de {@code inicio} (excluído). */
    static LocalDate somar(LocalDate inicio, int dias) {
        if (inicio == null) {
            return null;
        }
        LocalDate d = inicio;
        int contados = 0;
        while (contados < dias) {
            d = d.plusDays(1);
            if (util(d)) {
                contados++;
            }
        }
        return d;
    }

    /** Domingo de Páscoa (algoritmo de Meeus/Jones/Butcher). */
    static LocalDate pascoa(int ano) {
        int a = ano % 19;
        int b = ano / 100;
        int c = ano % 100;
        int d = b / 4;
        int e = b % 4;
        int f = (b + 8) / 25;
        int g = (b - f + 1) / 3;
        int h = (19 * a + b - d - g + 15) % 30;
        int i = c / 4;
        int k = c % 4;
        int l = (32 + 2 * e + 2 * i - h - k) % 7;
        int m = (a + 11 * h + 22 * l) / 451;
        int mes = (h + l - 7 * m + 114) / 31;
        int dia = ((h + l - 7 * m + 114) % 31) + 1;
        return LocalDate.of(ano, mes, dia);
    }
}
