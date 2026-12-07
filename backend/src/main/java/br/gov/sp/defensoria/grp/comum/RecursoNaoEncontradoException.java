package br.gov.sp.defensoria.grp.comum;

/** Registro inexistente. A API devolve HTTP 404. */
public class RecursoNaoEncontradoException extends RuntimeException {

    public RecursoNaoEncontradoException(String mensagem) {
        super(mensagem);
    }
}
