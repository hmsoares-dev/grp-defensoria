package br.gov.sp.defensoria.grp.orcamento.dominio;

import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;

/** Etapas antes da LOA: POS (proposta da Defensoria) e PLOA (projeto do Governo enviado à ALESP). */
public enum EtapaProposta {
    POS, PLOA;

    /** Como aparece no endereço da API: "pos" ou "ploa". */
    public static EtapaProposta daUrl(String etapa) {
        return switch (etapa) {
            case "pos" -> POS;
            case "ploa" -> PLOA;
            default -> throw new RecursoNaoEncontradoException("Etapa inválida: use pos ou ploa.");
        };
    }
}
