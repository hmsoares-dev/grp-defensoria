package br.gov.sp.defensoria.grp.receita.dominio;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.IntStream;

/** Os 12 valores mensais de uma previsão (janeiro = índice 0). Imutável. */
public record ValoresMensais(List<BigDecimal> valores) {

    public static final List<String> MESES = List.of("janeiro", "fevereiro", "março", "abril", "maio", "junho",
            "julho", "agosto", "setembro", "outubro", "novembro", "dezembro");

    public ValoresMensais {
        if (valores == null || valores.size() != 12) {
            throw new RegraNegocioException("Informe os valores dos 12 meses.");
        }
        for (BigDecimal v : valores) {
            if (v == null || v.signum() < 0) {
                throw new RegraNegocioException("Os valores mensais não podem ser vazios nem negativos.");
            }
        }
        valores = List.copyOf(valores);
    }

    public static ValoresMensais de(Map<Short, BigDecimal> porMes) {
        return new ValoresMensais(IntStream.rangeClosed(1, 12)
                .mapToObj(m -> porMes.getOrDefault((short) m, BigDecimal.ZERO)).toList());
    }

    public static ValoresMensais zerados() {
        return new ValoresMensais(IntStream.range(0, 12).mapToObj(i -> BigDecimal.ZERO).toList());
    }

    /** Valor do mês (1 a 12). */
    public BigDecimal mes(int mes) {
        return valores.get(mes - 1);
    }

    public BigDecimal total() {
        return valores.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Soma de janeiro até o mês informado. */
    public BigDecimal acumuladoAte(int mes) {
        return valores.subList(0, mes).stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public boolean mesmosValores(ValoresMensais outros) {
        return IntStream.rangeClosed(1, 12).allMatch(m -> mes(m).compareTo(outros.mes(m)) == 0);
    }

    public Map<Short, BigDecimal> comoMapa() {
        Map<Short, BigDecimal> mapa = new TreeMap<>();
        IntStream.rangeClosed(1, 12).forEach(m -> mapa.put((short) m, mes(m)));
        return mapa;
    }
}
