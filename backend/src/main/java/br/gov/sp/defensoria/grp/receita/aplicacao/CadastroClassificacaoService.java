package br.gov.sp.defensoria.grp.receita.aplicacao;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.receita.dominio.FonteRecurso;
import br.gov.sp.defensoria.grp.receita.dominio.NaturezaReceita;
import br.gov.sp.defensoria.grp.receita.infra.FonteRecursoRepository;
import br.gov.sp.defensoria.grp.receita.infra.NaturezaReceitaRepository;
import java.time.LocalDate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Inclusão de naturezas de receita e fontes de recurso (perfis Gestor e Administrador). */
@Service
@Transactional
public class CadastroClassificacaoService {

    private final NaturezaReceitaRepository naturezas;
    private final FonteRecursoRepository fontes;

    public CadastroClassificacaoService(NaturezaReceitaRepository naturezas, FonteRecursoRepository fontes) {
        this.naturezas = naturezas;
        this.fontes = fontes;
    }

    public NaturezaReceita incluirNatureza(String codigo, String descricao, boolean analitica,
                                           LocalDate vigenciaInicio, LocalDate vigenciaFim) {
        String cod = codigo.trim();
        if (naturezas.existsByCodigo(cod)) {
            throw new RegraNegocioException("Já existe natureza de receita com o código " + cod + ".");
        }
        if (vigenciaFim != null && vigenciaFim.isBefore(vigenciaInicio)) {
            throw new RegraNegocioException("O fim da vigência não pode ser anterior ao início.");
        }
        return naturezas.save(new NaturezaReceita(cod, descricao.trim(), analitica,
                vigenciaInicio, vigenciaFim));
    }

    public FonteRecurso incluirFonte(String codigo, String descricao) {
        String cod = codigo.trim();
        if (fontes.existsByCodigo(cod)) {
            throw new RegraNegocioException("Já existe fonte de recurso com o código " + cod + ".");
        }
        return fontes.save(new FonteRecurso(cod, descricao.trim()));
    }
}
