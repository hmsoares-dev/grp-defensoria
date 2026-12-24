package br.gov.sp.defensoria.grp.comum;

import java.time.Instant;

/** Outra pessoa alterou (ou excluiu) o registro depois que a tela o abriu. Nada foi gravado. */
public class EdicaoSimultaneaException extends RuntimeException {

    private final transient String versaoAtual;
    private final transient String alteradoPor;
    private final transient Instant alteradoEm;

    EdicaoSimultaneaException(String mensagem, String versaoAtual, String alteradoPor, Instant alteradoEm) {
        super(mensagem);
        this.versaoAtual = versaoAtual;
        this.alteradoPor = alteradoPor;
        this.alteradoEm = alteradoEm;
    }

    /** Versão a informar para gravar por cima do que está no banco agora. */
    public String getVersaoAtual() {
        return versaoAtual;
    }

    public String getAlteradoPor() {
        return alteradoPor;
    }

    public Instant getAlteradoEm() {
        return alteradoEm;
    }
}
