package br.gov.sp.defensoria.grp.comum.regras;

import java.util.Arrays;
import java.util.List;

/**
 * Aparência das telas. As cores do claro são o padrão oficial da Defensoria e ficam no frontend; as dos outros temas
 * são regras do sistema (Tabelas), porque a proposta ainda depende da validação da Comunicação.
 */
public enum TemaTela {

    CLARO("Claro", 0, 0),
    /** Contrastes mínimos do nível AA das WCAG. */
    ESCURO("Escuro", 4.5, 3),
    /** Contraste mínimo do nível AAA das WCAG para texto. */
    ALTO_CONTRASTE("Alto contraste", 7, 3);

    private final String nome;
    private final double contrasteTexto;
    private final double contrasteElemento;

    TemaTela(String nome, double contrasteTexto, double contrasteElemento) {
        this.nome = nome;
        this.contrasteTexto = contrasteTexto;
        this.contrasteElemento = contrasteElemento;
    }

    public String nome() { return nome; }
    double contrasteTexto() { return contrasteTexto; }
    double contrasteElemento() { return contrasteElemento; }

    /** A regra que diz se o usuário pode escolher o tema; null no claro, que está sempre disponível. */
    public RegraSistema disponibilidade() {
        return this == CLARO ? null : RegraSistema.valueOf("TEMA_" + name() + "_DISPONIVEL");
    }

    /** As regras com as cores do tema (nenhuma no claro). */
    public List<RegraSistema> cores() {
        return Arrays.stream(RegraSistema.values()).filter(r -> r.cor() != null && r.cor().tema() == this).toList();
    }
}
