package br.gov.sp.defensoria.grp.comum.regras;

import br.gov.sp.defensoria.grp.comum.Trava;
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
            "Em que ano conta o estorno feito em ano diferente do da receita.", Opcoes.ANO_ANTERIOR.subList(0, 2)),

    GERAL_JUSTIFICATIVA_MINIMA(Opcoes.GRUPO_GERAL, "Tamanho mínimo da justificativa",
            "Quantas letras, no mínimo, o Administrador Geral escreve para liberar uma regra.", Opcoes.JUSTIFICATIVA),
    GERAL_PAGAMENTO_SEM_ATESTE(Trava.PAGAMENTO_SEM_ATESTE),
    GERAL_DOCUMENTO_COM_MOVIMENTO(Trava.DOCUMENTO_COM_MOVIMENTO),
    GERAL_EXCLUSAO_EM_CADEIA(Trava.EXCLUSAO_EM_CADEIA),
    GERAL_EMPENHO_COM_NOTA(Trava.EMPENHO_COM_NOTA),
    GERAL_SALDO_DOTACAO(Trava.SALDO_DOTACAO),
    GERAL_CONTRATO_ENCERRADO(Trava.CONTRATO_ENCERRADO),
    GERAL_ATESTE_PAGO(Trava.ATESTE_PAGO),
    GERAL_PROCESSO_DECIDIDO(Trava.PROCESSO_DECIDIDO),
    GERAL_EXCLUSAO_CONTRATO(Trava.EXCLUSAO_CONTRATO),
    GERAL_MES_FECHADO(Trava.MES_FECHADO),
    GERAL_RECEITA_ESTORNADA(Trava.RECEITA_ESTORNADA),
    GERAL_RECEITA_LANCADA(Trava.RECEITA_LANCADA),
    GERAL_EXCLUSAO_PREVISAO(Trava.EXCLUSAO_PREVISAO),
    GERAL_LOA_PUBLICADA(Trava.LOA_PUBLICADA),
    GERAL_ALTERACAO_EFETIVADA(Trava.ALTERACAO_EFETIVADA),
    GERAL_LICITACAO_ENCERRADA(Trava.LICITACAO_ENCERRADA),
    GERAL_LICITACAO_FORA_DA_PREPARATORIA(Trava.LICITACAO_FORA_DA_PREPARATORIA),
    GERAL_EXCLUSAO_LICITACAO(Trava.EXCLUSAO_LICITACAO),
    GERAL_PNCP_PUBLICADO(Trava.PNCP_PUBLICADO);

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
        static final String GRUPO_GERAL = "Administrador Geral";
        static final List<Opcao> JUSTIFICATIVA = List.of(
                new Opcao("10", "10 letras", "Aceita uma justificativa curta."),
                new Opcao("20", "20 letras", "Pede pelo menos uma frase curta."),
                new Opcao("50", "50 letras", "Pede uma frase completa."),
                new Opcao("100", "100 letras", "Pede uma explicação detalhada."));
        static final List<Opcao> LIBERACAO = List.of(
                new Opcao(RegraSistema.PERMITE, "O Administrador Geral pode liberar", "Ele justifica, e a liberação fica na Auditoria."),
                new Opcao(RegraSistema.NAO_PERMITE, "Ninguém pode liberar", "A regra vale também para o Administrador Geral."));
    }

    public static final String PERMITE = "PERMITE";
    public static final String NAO_PERMITE = "NAO_PERMITE";

    private final String grupo;
    private final String nome;
    private final String descricao;
    private final List<Opcao> opcoes;

    RegraSistema(Area modulo, String nome, String descricao, List<Opcao> opcoes) {
        this(modulo.nome(), nome, descricao, opcoes);
    }

    /** Se o Administrador Geral pode liberar a trava. Cada {@link Trava} tem a sua, com o mesmo nome. */
    RegraSistema(Trava trava) {
        this(Opcoes.GRUPO_GERAL, trava.nome(), "Módulo " + trava.area().nome() + ".", Opcoes.LIBERACAO);
    }

    RegraSistema(String grupo, String nome, String descricao, List<Opcao> opcoes) {
        this.grupo = grupo;
        this.nome = nome;
        this.descricao = descricao;
        this.opcoes = opcoes;
    }

    public static RegraSistema daTrava(Trava trava) {
        return valueOf("GERAL_" + trava.name());
    }

    /** Título em que a regra aparece na tela. */
    public String grupo() { return grupo; }
    public String nome() { return nome; }
    public String descricao() { return descricao; }
    public List<Opcao> opcoes() { return opcoes; }

    public String padrao() { return opcoes.getFirst().valor(); }

    public boolean aceita(String valor) {
        return opcoes.stream().anyMatch(o -> o.valor().equals(valor));
    }
}
