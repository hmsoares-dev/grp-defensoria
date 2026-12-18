package br.gov.sp.defensoria.grp.orcamento;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** O que o módulo de Orçamento oferece ao módulo de Contratos: as naturezas de despesa. */
public interface OrcamentoParaContratos {

    record NaturezaDespesa(Long id, String codigo, String descricao) {
    }

    Optional<NaturezaDespesa> naturezaDespesa(Long id);

    List<NaturezaDespesa> naturezasDespesa(Collection<Long> ids);
}
