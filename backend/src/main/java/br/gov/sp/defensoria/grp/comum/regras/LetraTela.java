package br.gov.sp.defensoria.grp.comum.regras;

import java.util.Arrays;
import java.util.List;

/**
 * Tipos de fonte das telas que o Administrador pode escolher em Tabelas ({@link RegraSistema#LETRA_DAS_TELAS}). No
 * código se chama "letra" para não confundir com a fonte de recurso. Uma nova entra aqui e em letras.ts, que tem os
 * arquivos.
 */
public enum LetraTela {

    FIGTREE("Figtree", "Do padrão visual da Defensoria."),
    OPEN_SANS("Open Sans", "Letras abertas e neutras."),
    ARIAL("Arial", "Comum em documentos e ofícios."),
    ROBOTO("Roboto", "Comum em celulares e sistemas do Google."),
    LATO("Lato", "Traço suave e arredondado."),
    MONTSERRAT("Montserrat", "Letras largas, de aparência moderna."),
    ATKINSON("Atkinson Hyperlegible", "Diferencia letras parecidas, para baixa visão."),
    LEXEND("Lexend", "Letras mais largas e espaçadas.");

    private final String nome;
    private final String explicacao;

    LetraTela(String nome, String explicacao) {
        this.nome = nome;
        this.explicacao = explicacao;
    }

    static List<RegraSistema.Opcao> opcoes() {
        return Arrays.stream(values()).map(l -> new RegraSistema.Opcao(l.name(), l.nome, l.explicacao)).toList();
    }
}
