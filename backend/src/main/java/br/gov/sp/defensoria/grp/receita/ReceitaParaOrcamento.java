package br.gov.sp.defensoria.grp.receita;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * O que o módulo de Receita oferece ao módulo de Orçamento: as fontes de recurso
 * e a receita estimada na LOA (valor inicial da Previsão de Receita).
 */
public interface ReceitaParaOrcamento {

    record Fonte(Long id, String codigo, String descricao) {
    }

    record Unidade(Long id, String codigo, String nome) {
    }

    /** Receita estimada na LOA, somada por UG + natureza + fonte. */
    record ReceitaEstimada(Unidade unidadeGestora, String naturezaCodigo, String naturezaDescricao, Fonte fonte,
                           BigDecimal valor) {
    }

    Optional<Fonte> fonte(Long id);

    List<Fonte> fontes(Collection<Long> ids);

    List<ReceitaEstimada> receitaEstimadaNaLoa(int exercicio);

    /** Espera as previsões em gravação e segura as próximas até o fim da transação (publicação da LOA). */
    void travarPrevisoes(int exercicio);

    /** Todas as fontes de recurso (para a importação da LOA achar a fonte equivalente). */
    List<Fonte> todasFontes();

    /** Cria a fonte de recurso (importação da LOA, feita pelo Administrador). Recusa código repetido. */
    Fonte criarFonte(String codigo, String descricao);
}
