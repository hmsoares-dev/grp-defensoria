package br.gov.sp.defensoria.grp.receita.api;

import br.gov.sp.defensoria.grp.receita.dominio.FonteRecurso;
import br.gov.sp.defensoria.grp.receita.dominio.NaturezaReceita;
import br.gov.sp.defensoria.grp.receita.infra.FonteRecursoRepository;
import br.gov.sp.defensoria.grp.receita.infra.NaturezaReceitaRepository;
import java.time.LocalDate;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Consulta das tabelas de classificação da receita. */
@RestController
@RequestMapping("/api/v1")
@Transactional(readOnly = true)
class ClassificacaoController {

    private final NaturezaReceitaRepository naturezas;
    private final FonteRecursoRepository fontes;

    ClassificacaoController(NaturezaReceitaRepository naturezas, FonteRecursoRepository fontes) {
        this.naturezas = naturezas;
        this.fontes = fontes;
    }

    @GetMapping("/naturezas-receita")
    List<NaturezaReceitaDto> naturezas() {
        return naturezas.findAllByOrderByCodigoAsc().stream().map(NaturezaReceitaDto::de).toList();
    }

    @GetMapping("/fontes-recurso")
    List<FonteRecursoDto> fontes() {
        return fontes.findAllByOrderByCodigoAsc().stream().map(FonteRecursoDto::de).toList();
    }

    record NaturezaReceitaDto(Long id, String codigo, String descricao, boolean analitica,
                              LocalDate vigenciaInicio, LocalDate vigenciaFim) {
        static NaturezaReceitaDto de(NaturezaReceita n) {
            return new NaturezaReceitaDto(n.getId(), n.getCodigo(), n.getDescricao(), n.isAnalitica(),
                    n.getVigenciaInicio(), n.getVigenciaFim());
        }
    }

    record FonteRecursoDto(Long id, String codigo, String descricao, boolean ativa) {
        static FonteRecursoDto de(FonteRecurso f) {
            return new FonteRecursoDto(f.getId(), f.getCodigo(), f.getDescricao(), f.isAtiva());
        }
    }
}
