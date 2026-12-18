package br.gov.sp.defensoria.grp.orcamento.aplicacao;

import br.gov.sp.defensoria.grp.orcamento.OrcamentoParaContratos;
import br.gov.sp.defensoria.grp.orcamento.dominio.ClassificacaoDespesa;
import br.gov.sp.defensoria.grp.orcamento.dominio.TipoClassificacaoDespesa;
import br.gov.sp.defensoria.grp.orcamento.infra.ClassificacaoDespesaRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class OrcamentoParaContratosService implements OrcamentoParaContratos {

    private final ClassificacaoDespesaRepository classificacoes;

    OrcamentoParaContratosService(ClassificacaoDespesaRepository classificacoes) {
        this.classificacoes = classificacoes;
    }

    @Override
    public Optional<NaturezaDespesa> naturezaDespesa(Long id) {
        return classificacoes.findById(id).filter(c -> c.getTipo() == TipoClassificacaoDespesa.NATUREZA)
                .map(OrcamentoParaContratosService::de);
    }

    @Override
    public List<NaturezaDespesa> naturezasDespesa(Collection<Long> ids) {
        return classificacoes.findAllById(ids).stream().map(OrcamentoParaContratosService::de).toList();
    }

    private static NaturezaDespesa de(ClassificacaoDespesa c) {
        return new NaturezaDespesa(c.getId(), c.getCodigo(), c.getDescricao());
    }
}
