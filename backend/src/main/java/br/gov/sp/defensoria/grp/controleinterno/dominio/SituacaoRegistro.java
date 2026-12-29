package br.gov.sp.defensoria.grp.controleinterno.dominio;

/** Situação do apontamento ou do pedido. É fixa porque decide se o prazo ainda corre e se o registro está encerrado. */
public enum SituacaoRegistro {
    A_PROVIDENCIAR(true, false),
    EM_ANDAMENTO(true, false),
    /** A Defensoria já respondeu e aguarda o Tribunal: o prazo não corre mais. */
    RESPONDIDO(false, false),
    ATENDIDO(false, true),
    /** Encerrado sem providência, com justificativa (não acolhido pelo Tribunal, perdeu o objeto...). */
    ENCERRADO(false, true);

    private final boolean prazoCorre;
    private final boolean encerra;

    SituacaoRegistro(boolean prazoCorre, boolean encerra) {
        this.prazoCorre = prazoCorre;
        this.encerra = encerra;
    }

    public boolean prazoCorre() {
        return prazoCorre;
    }

    public boolean encerra() {
        return encerra;
    }
}
