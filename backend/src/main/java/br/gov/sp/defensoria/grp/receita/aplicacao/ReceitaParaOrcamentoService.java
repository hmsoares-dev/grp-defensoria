package br.gov.sp.defensoria.grp.receita.aplicacao;

import br.gov.sp.defensoria.grp.receita.ReceitaParaOrcamento;
import br.gov.sp.defensoria.grp.receita.dominio.FonteRecurso;
import br.gov.sp.defensoria.grp.receita.infra.FonteRecursoRepository;
import br.gov.sp.defensoria.grp.receita.infra.PrevisaoReceitaRepository;
import br.gov.sp.defensoria.grp.receita.infra.TravaReceita;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class ReceitaParaOrcamentoService implements ReceitaParaOrcamento {

    private final FonteRecursoRepository fontes;
    private final PrevisaoReceitaRepository previsoes;
    private final TravaReceita trava;
    private final NomenclaturaDasFontes nomenclatura;

    ReceitaParaOrcamentoService(FonteRecursoRepository fontes, PrevisaoReceitaRepository previsoes,
                                TravaReceita trava, NomenclaturaDasFontes nomenclatura) {
        this.fontes = fontes;
        this.previsoes = previsoes;
        this.trava = trava;
        this.nomenclatura = nomenclatura;
    }

    @Override
    public Optional<Fonte> fonte(Long id) {
        return fontes.findById(id).map(ReceitaParaOrcamentoService::de);
    }

    @Override
    public List<Fonte> fontes(Collection<Long> ids) {
        return fontes.findAllById(ids).stream().map(ReceitaParaOrcamentoService::de).toList();
    }

    @Override
    public List<ReceitaEstimada> receitaEstimadaNaLoa(int exercicio) {
        return previsoes.doExercicio((short) exercicio, null).stream()
                .map(p -> new ReceitaEstimada(
                        new Unidade(p.getUnidadeGestora().getId(), p.getUnidadeGestora().getCodigo(),
                                p.getUnidadeGestora().getNome()),
                        p.getNatureza().getCodigo(), p.getNatureza().getDescricao(), de(p.getFonte()),
                        p.getValorInicial()))
                .toList();
    }

    @Override
    @Transactional
    public void travarPrevisoes(int exercicio) {
        trava.paraFechar(exercicio);
    }

    @Override
    public List<Fonte> todasFontes() {
        return fontes.findAllByOrderByCodigoAsc().stream().map(ReceitaParaOrcamentoService::de).toList();
    }

    @Override
    @Transactional
    public Fonte criarFonte(String codigo, String descricao) {
        return de(nomenclatura.incluir(codigo, descricao));
    }

    private static Fonte de(FonteRecurso f) {
        return new Fonte(f.getId(), f.getCodigo(), f.getDescricao());
    }
}
