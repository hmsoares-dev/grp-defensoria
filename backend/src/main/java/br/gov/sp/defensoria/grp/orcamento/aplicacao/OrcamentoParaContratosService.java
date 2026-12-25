package br.gov.sp.defensoria.grp.orcamento.aplicacao;

import br.gov.sp.defensoria.grp.comum.TravaDeSaldo;
import br.gov.sp.defensoria.grp.orcamento.OrcamentoParaContratos;
import br.gov.sp.defensoria.grp.orcamento.dominio.ClassificacaoDespesa;
import br.gov.sp.defensoria.grp.orcamento.dominio.DotacaoInicial;
import br.gov.sp.defensoria.grp.orcamento.dominio.TipoClassificacaoDespesa;
import br.gov.sp.defensoria.grp.orcamento.infra.ClassificacaoDespesaRepository;
import br.gov.sp.defensoria.grp.orcamento.infra.DotacaoInicialRepository;
import br.gov.sp.defensoria.grp.orcamento.infra.LoaRepository;
import br.gov.sp.defensoria.grp.receita.ReceitaParaOrcamento;
import br.gov.sp.defensoria.grp.receita.ReceitaParaOrcamento.Fonte;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class OrcamentoParaContratosService implements OrcamentoParaContratos {

    private final ClassificacaoDespesaRepository classificacoes;
    private final DotacaoInicialRepository dotacoes;
    private final LoaRepository loas;
    private final ReceitaParaOrcamento receita;
    private final SaldoDotacoesService saldos;
    private final TravaDeSaldo trava;

    OrcamentoParaContratosService(ClassificacaoDespesaRepository classificacoes, DotacaoInicialRepository dotacoes,
                                  LoaRepository loas, ReceitaParaOrcamento receita, SaldoDotacoesService saldos,
                                  TravaDeSaldo trava) {
        this.classificacoes = classificacoes;
        this.dotacoes = dotacoes;
        this.loas = loas;
        this.receita = receita;
        this.saldos = saldos;
        this.trava = trava;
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

    @Override
    public List<Dotacao> dotacoes(int exercicio, Long unidadeGestoraId) {
        return loas.findByExercicio((short) exercicio)
                .map(loa -> converter(dotacoes.daLoa(loa.getId(), unidadeGestoraId)))
                .orElse(List.of());
    }

    @Override
    public List<Dotacao> dotacoesPorId(Collection<Long> ids) {
        return ids.isEmpty() ? List.of() : converter(dotacoes.findAllById(ids));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void travarDotacao(Long id) {
        trava.travar(DotacaoInicial.TABELA, id);
    }

    private List<Dotacao> converter(List<DotacaoInicial> lista) {
        Map<Long, Fonte> fontes = receita.fontes(lista.stream().map(DotacaoInicial::getFonteId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Fonte::id, Function.identity()));
        Map<Long, java.math.BigDecimal> atualizadas = saldos.atualizadas(lista);
        return lista.stream().map(d -> {
            Fonte f = fontes.get(d.getFonteId());
            return new Dotacao(d.getId(), d.getLoa().getExercicio(), d.getUnidadeGestora().getId(),
                    d.getProgramaTrabalho(), d.getAcao().getDescricao(), d.getNatureza().getCodigo(),
                    d.getNatureza().getDescricao(), f == null ? "?" : f.codigo(), f == null ? "" : f.descricao(),
                    atualizadas.get(d.getId()));
        }).toList();
    }

    private static NaturezaDespesa de(ClassificacaoDespesa c) {
        return new NaturezaDespesa(c.getId(), c.getCodigo(), c.getDescricao());
    }
}
