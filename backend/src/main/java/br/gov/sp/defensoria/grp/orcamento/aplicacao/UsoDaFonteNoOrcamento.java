package br.gov.sp.defensoria.grp.orcamento.aplicacao;

import br.gov.sp.defensoria.grp.orcamento.infra.AlteracaoOrcamentariaRepository;
import br.gov.sp.defensoria.grp.orcamento.infra.DotacaoInicialRepository;
import br.gov.sp.defensoria.grp.orcamento.infra.PropostaOrcamentariaRepository;
import br.gov.sp.defensoria.grp.receita.UsoDaFonte;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/** Informa à Receita onde o Orçamento usa uma fonte de recurso. */
@Component
class UsoDaFonteNoOrcamento implements UsoDaFonte {

    private final DotacaoInicialRepository dotacoes;
    private final PropostaOrcamentariaRepository propostas;
    private final AlteracaoOrcamentariaRepository alteracoes;

    UsoDaFonteNoOrcamento(DotacaoInicialRepository dotacoes, PropostaOrcamentariaRepository propostas,
                          AlteracaoOrcamentariaRepository alteracoes) {
        this.dotacoes = dotacoes;
        this.propostas = propostas;
        this.alteracoes = alteracoes;
    }

    @Override
    public List<String> usosDaFonte(Long fonteId) {
        List<String> usos = new ArrayList<>();
        if (dotacoes.existsByFonteId(fonteId)) {
            usos.add("dotações da LOA");
        }
        if (propostas.existsByFonteId(fonteId)) {
            usos.add("POS/PLOA");
        }
        if (alteracoes.existeItemComFonte(fonteId)) {
            usos.add("créditos e remanejamentos");
        }
        return usos;
    }
}
