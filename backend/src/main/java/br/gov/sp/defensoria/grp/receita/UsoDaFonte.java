package br.gov.sp.defensoria.grp.receita;

import java.util.List;

/**
 * Módulos que guardam fontes de recurso em seus registros implementam esta interface, para a Receita
 * saber onde a fonte é usada antes de excluí-la ou trocar o código.
 */
public interface UsoDaFonte {

    /** Onde a fonte é usada, em palavras para a tela (ex.: "dotações da LOA"); vazio se não é usada. */
    List<String> usosDaFonte(Long fonteId);
}
