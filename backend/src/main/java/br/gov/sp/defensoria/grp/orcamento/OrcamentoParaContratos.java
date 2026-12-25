package br.gov.sp.defensoria.grp.orcamento;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** O que o módulo de Orçamento oferece ao módulo de Contratos: naturezas de despesa e dotações da LOA. */
public interface OrcamentoParaContratos {

    record NaturezaDespesa(Long id, String codigo, String descricao) {
    }

    /** Dotação da LOA por onde o contrato é empenhado; valor = dotação atualizada (LOA + créditos − reduções). */
    record Dotacao(Long id, int exercicio, Long unidadeGestoraId, String programaTrabalho, String acaoDescricao,
                   String naturezaCodigo, String naturezaDescricao, String fonteCodigo, String fonteDescricao,
                   BigDecimal valor) {
    }

    Optional<NaturezaDespesa> naturezaDespesa(Long id);

    List<NaturezaDespesa> naturezasDespesa(Collection<Long> ids);

    /** Dotações da LOA do exercício (vazio se não houver LOA), só da UG quando informada. */
    List<Dotacao> dotacoes(int exercicio, Long unidadeGestoraId);

    List<Dotacao> dotacoesPorId(Collection<Long> ids);

    /**
     * Segura a dotação até o fim da transação, para que dois empenhos (ou um empenho e uma redução) não gastem o
     * mesmo saldo. Chamar antes de ler a dotação e de somar o empenhado.
     */
    void travarDotacao(Long id);
}
