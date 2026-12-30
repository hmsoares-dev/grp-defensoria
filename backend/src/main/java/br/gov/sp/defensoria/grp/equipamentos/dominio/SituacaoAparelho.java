package br.gov.sp.defensoria.grp.equipamentos.dominio;

/** Situação do aparelho. É fixa porque decide se ele pode ser entregue e se a linha está ocupada. */
public enum SituacaoAparelho {
    DISPONIVEL, EM_USO, MANUTENCAO,
    /** Perdido, furtado ou roubado. */
    EXTRAVIADO,
    /** Devolvido à operadora, descartado... Não volta a ser entregue. */
    BAIXADO;

    /** A linha do aparelho extraviado ou baixado pode passar para outro. */
    public boolean ocupaLinha() {
        return this != EXTRAVIADO && this != BAIXADO;
    }
}
