package br.gov.sp.defensoria.grp.orcamento.aplicacao;

import br.gov.sp.defensoria.grp.orcamento.dominio.SituacaoLoa;
import br.gov.sp.defensoria.grp.orcamento.infra.LoaRepository;
import br.gov.sp.defensoria.grp.receita.LoaPublicada;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
class LoaPublicadaService implements LoaPublicada {

    private final LoaRepository loas;

    LoaPublicadaService(LoaRepository loas) {
        this.loas = loas;
    }

    @Override
    public boolean publicada(int exercicio) {
        return loas.findByExercicio((short) exercicio).filter(l -> l.getSituacao() == SituacaoLoa.PUBLICADA).isPresent();
    }
}
