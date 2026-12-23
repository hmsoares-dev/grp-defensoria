package br.gov.sp.defensoria.grp.comum;

/**
 * A operação é permitida, mas parece engano: a pessoa precisa confirmar. A API devolve HTTP 409 com
 * "confirmar": true, e a tela repete o pedido com a confirmação.
 */
public class ConfirmacaoNecessariaException extends RuntimeException {

    public ConfirmacaoNecessariaException(String mensagem) {
        super(mensagem);
    }
}
