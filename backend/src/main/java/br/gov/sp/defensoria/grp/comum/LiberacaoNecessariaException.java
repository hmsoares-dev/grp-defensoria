package br.gov.sp.defensoria.grp.comum;

/**
 * A operação esbarra numa {@link Trava} que o Administrador Geral pode deixar passar. A tela mostra a mensagem,
 * pede a justificativa e repete o pedido. Para os demais usuários é uma regra de negócio comum.
 */
public class LiberacaoNecessariaException extends RegraNegocioException {

    private final Trava trava;

    public LiberacaoNecessariaException(Trava trava, String mensagem) {
        super(mensagem);
        this.trava = trava;
    }

    public Trava getTrava() {
        return trava;
    }
}
