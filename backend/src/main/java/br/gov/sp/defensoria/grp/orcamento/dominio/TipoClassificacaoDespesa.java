package br.gov.sp.defensoria.grp.orcamento.dominio;

import java.util.regex.Pattern;

/** Tabelas de classificação da despesa, com o formato do código de cada uma. */
public enum TipoClassificacaoDespesa {
    FUNCAO("função", "\\d{2}", "00"),
    SUBFUNCAO("subfunção", "\\d{3}", "000"),
    PROGRAMA("programa", "\\d{4}", "0000"),
    ACAO("ação", "\\d{4}", "0000"),
    NATUREZA("natureza da despesa", "\\d\\.\\d\\.\\d{2}\\.\\d{2}", "0.0.00.00");

    private final String nome;
    private final Pattern formato;
    private final String exemplo;

    TipoClassificacaoDespesa(String nome, String formato, String exemplo) {
        this.nome = nome;
        this.formato = Pattern.compile(formato);
        this.exemplo = exemplo;
    }

    public String nome() { return nome; }
    public String exemplo() { return exemplo; }
    public boolean codigoValido(String codigo) { return formato.matcher(codigo).matches(); }
}
