package br.gov.sp.defensoria.grp.comum;

/** Violação de regra de negócio. A API devolve HTTP 422 com a mensagem para o usuário. */
public class RegraNegocioException extends RuntimeException {

    public RegraNegocioException(String mensagem) {
        super(mensagem);
    }
}
