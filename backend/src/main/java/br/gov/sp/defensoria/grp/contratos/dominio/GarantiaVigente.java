package br.gov.sp.defensoria.grp.contratos.dominio;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.Comparator;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Garantia que o contrato tem num dia, juntando a do contrato e as dos aditivos (complemento ou renovação). A validade
 * é a mais distante entre as que ainda não foram devolvidas, como a vigência do contrato com as prorrogações.
 *
 * @param validade null quando nenhuma tem validade informada (a caução em dinheiro não vence)
 */
public record GarantiaVigente(LocalDate validade) {

    /** A garantia do contrato em {@code hoje}; null se não tem garantia ou se todas já foram devolvidas. */
    public static GarantiaVigente de(Contrato contrato, Collection<Aditivo> aditivos, LocalDate hoje) {
        var naoDevolvidas = Stream.concat(
                        contrato.isComGarantia() ? Stream.of(new Parte(contrato.getGarantiaDataValidade(),
                                contrato.getGarantiaDataDevolucao())) : Stream.empty(),
                        aditivos.stream().filter(Aditivo::isComGarantia)
                                .map(a -> new Parte(a.getGarantiaDataValidade(), a.getGarantiaDataDevolucao())))
                .filter(p -> p.devolucao() == null || p.devolucao().isAfter(hoje)).toList();
        return naoDevolvidas.isEmpty() ? null : new GarantiaVigente(naoDevolvidas.stream().map(Parte::validade)
                .filter(Objects::nonNull).max(Comparator.naturalOrder()).orElse(null));
    }

    private record Parte(LocalDate validade, LocalDate devolucao) {
    }

    /** Dias que faltam para a garantia vencer (negativo se já venceu); null sem validade. */
    public Long diasParaVencimento(LocalDate hoje) {
        return validade == null ? null : ChronoUnit.DAYS.between(hoje, validade);
    }

    /** A garantia acaba antes do contrato: precisa ser renovada mesmo que ainda falte muito. */
    public boolean terminaAntesDe(LocalDate fimDoContrato) {
        return validade != null && validade.isBefore(fimDoContrato);
    }
}
