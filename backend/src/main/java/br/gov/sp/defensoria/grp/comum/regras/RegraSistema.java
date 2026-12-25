package br.gov.sp.defensoria.grp.comum.regras;

import br.gov.sp.defensoria.grp.comum.acesso.Area;
import java.util.List;

/**
 * Regras que o Administrador muda em Tabelas, sem alterar o código. Cada mudança vale a partir de uma data e a
 * anterior fica no histórico ({@link VigenciaRegra}).
 * <p>
 * Regra nova: um item aqui (a primeira opção é a que vale se nada foi definido) e a vigência inicial numa migração.
 * Quem aplica a regra pergunta a {@link RegrasDoSistema#valor} com a data do fato, nunca com a data de hoje, e guarda
 * no próprio registro o resultado, para que uma mudança futura não altere o que já foi feito.
 */
public enum RegraSistema {

    RECEITA_RESTITUICAO_ANO_ANTERIOR(Area.RECEITA, "Restituição de receita de ano anterior",
            "Em que ano conta a restituição (ou devolução ao Tesouro) feita em ano diferente do da receita.",
            Opcoes.ANO_ANTERIOR),
    RECEITA_DEDUCAO_ANO_ANTERIOR(Area.RECEITA, "Dedução de receita de ano anterior",
            "Em que ano conta a dedução feita em ano diferente do da receita.", Opcoes.ANO_ANTERIOR),
    RECEITA_ESTORNO_ANO_ANTERIOR(Area.RECEITA, "Estorno de receita de ano anterior",
            "Em que ano conta o estorno feito em ano diferente do da receita.", Opcoes.ANO_ANTERIOR.subList(0, 2));

    /** @param explicacao o que acontece na prática, para quem vai escolher */
    public record Opcao(String valor, String nome, String explicacao) {
    }

    private static final class Opcoes {
        static final List<Opcao> ANO_ANTERIOR = List.of(
                new Opcao("ANO_DO_LANCAMENTO", "Diminui a receita do ano em que foi feito o lançamento",
                        "O ano anterior não muda. O valor sai no mês do próprio lançamento."),
                new Opcao("ANO_DA_RECEITA", "Diminui a receita do ano em que o dinheiro entrou",
                        "O valor sai em dezembro do ano da receita. Esse mês precisa estar aberto."),
                new Opcao("NAO_DIMINUI", "Não diminui a receita de nenhum ano",
                        "O lançamento fica registrado, mas não entra nos totais nem no Previsto x realizado. "
                                + "Serve para quando o valor é pago como despesa."));
    }

    private final Area modulo;
    private final String nome;
    private final String descricao;
    private final List<Opcao> opcoes;

    RegraSistema(Area modulo, String nome, String descricao, List<Opcao> opcoes) {
        this.modulo = modulo;
        this.nome = nome;
        this.descricao = descricao;
        this.opcoes = opcoes;
    }

    public Area modulo() { return modulo; }
    public String nome() { return nome; }
    public String descricao() { return descricao; }
    public List<Opcao> opcoes() { return opcoes; }

    public String padrao() { return opcoes.getFirst().valor(); }

    public boolean aceita(String valor) {
        return opcoes.stream().anyMatch(o -> o.valor().equals(valor));
    }
}
