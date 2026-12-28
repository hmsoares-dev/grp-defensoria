package br.gov.sp.defensoria.grp.unidades.dominio;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Endereço da Unidade. Pode ficar incompleto enquanto a regra UNIDADE_ENDERECO não o exigir. */
@Embeddable
public record Endereco(
        @Column(length = 9) String cep,
        @Column(length = 300) String logradouro,
        @Column(length = 20) String numero,
        @Column(length = 100) String complemento,
        @Column(length = 100) String bairro,
        @Column(length = 100) String municipio,
        @Column(nullable = false, length = 2) String uf) {

    private static final Pattern CEP = Pattern.compile("(\\d{5})-?(\\d{3})");
    private static final Pattern UF = Pattern.compile("[A-Z]{2}");

    /** Confere e arruma o que foi digitado: CEP com traço e UF em maiúsculas (SP quando vazia). */
    public Endereco normalizado() {
        String c = Textos.opcional(cep, 9, "O CEP");
        if (c != null && !CEP.matcher(c).matches()) {
            throw new RegraNegocioException("CEP inválido: use 00000-000.");
        }
        String u = uf == null || uf.isBlank() ? "SP" : uf.trim().toUpperCase(Locale.ROOT);
        if (!UF.matcher(u).matches()) {
            throw new RegraNegocioException("UF inválida.");
        }
        return new Endereco(c == null ? null : CEP.matcher(c).replaceFirst("$1-$2"),
                Textos.opcional(logradouro, 300, "O logradouro"), Textos.opcional(numero, 20, "O número"),
                Textos.opcional(complemento, 100, "O complemento"), Textos.opcional(bairro, 100, "O bairro"),
                Textos.opcional(municipio, 100, "O município"), u);
    }

    /** Tudo preenchido, menos o complemento, que nem todo endereço tem. */
    public boolean completo() {
        return Stream.of(cep, logradouro, numero, bairro, municipio).noneMatch(v -> v == null || v.isBlank());
    }

    /** Numa linha, igual ao da visão unidades.unidade_atual; nulo se não há nada preenchido. */
    public String resumido() {
        String rua = juntar(", ", logradouro, numero, complemento);
        String linha = juntar(" - ", rua.isEmpty() ? null : rua, bairro, municipio == null ? null : municipio + "/" + uf,
                cep == null ? null : "CEP " + cep);
        return linha.isEmpty() ? null : linha;
    }

    /** Como aparece na Auditoria. */
    @Override
    public String toString() {
        String linha = resumido();
        return linha == null ? "(sem endereço)" : linha;
    }

    private static String juntar(String separador, String... partes) {
        return Stream.of(partes).filter(p -> p != null).collect(Collectors.joining(separador));
    }
}
