package br.gov.sp.defensoria.grp.licitacoes.dominio;

import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.Forma;
import java.util.List;

/**
 * Fases do processo (Lei 14.133/2021, art. 17 para licitação; art. 72 para contratação direta). Na
 * licitação, a habilitação pode vir antes do julgamento (art. 17, §1º): por isso é possível pular fases.
 */
public enum Fase {
    PREPARATORIA("Preparatória", "Preparatória"),
    DIVULGACAO("Divulgação do edital", "Divulgação do aviso ou do ato"),
    PROPOSTAS("Propostas e lances", "Propostas (dispensa com disputa)"),
    JULGAMENTO("Julgamento", "Julgamento"),
    HABILITACAO("Habilitação", "Habilitação"),
    RECURSAL("Recursal", "Recursal"),
    HOMOLOGACAO("Homologação e adjudicação", "Autorização da contratação"),
    ENCERRADA("Encerrada", "Encerrada");

    private final String nomeLicitacao;
    private final String nomeDireta;

    Fase(String nomeLicitacao, String nomeDireta) {
        this.nomeLicitacao = nomeLicitacao;
        this.nomeDireta = nomeDireta;
    }

    public String nome(Forma forma) {
        return forma == Forma.LICITACAO ? nomeLicitacao : nomeDireta;
    }

    /** Ordem das fases para a forma de contratação (sem a fase final ENCERRADA). */
    public static List<Fase> sequencia(Forma forma) {
        return forma == Forma.LICITACAO
                ? List.of(PREPARATORIA, DIVULGACAO, PROPOSTAS, JULGAMENTO, HABILITACAO, RECURSAL, HOMOLOGACAO)
                : List.of(PREPARATORIA, DIVULGACAO, PROPOSTAS, HABILITACAO, HOMOLOGACAO);
    }
}
