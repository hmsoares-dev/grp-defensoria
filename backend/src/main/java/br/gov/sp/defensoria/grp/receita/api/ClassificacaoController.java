package br.gov.sp.defensoria.grp.receita.api;

import br.gov.sp.defensoria.grp.comum.Versao;
import br.gov.sp.defensoria.grp.receita.aplicacao.CadastroClassificacaoService;
import br.gov.sp.defensoria.grp.receita.dominio.FonteRecurso;
import br.gov.sp.defensoria.grp.receita.dominio.NaturezaReceita;
import br.gov.sp.defensoria.grp.receita.infra.FonteRecursoRepository;
import br.gov.sp.defensoria.grp.receita.infra.NaturezaReceitaRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Consulta, inclusão, alteração e exclusão nas tabelas de classificação da receita. */
@RestController
@RequestMapping("/api/v1")
@Transactional(readOnly = true)
class ClassificacaoController {

    private final NaturezaReceitaRepository naturezas;
    private final FonteRecursoRepository fontes;
    private final CadastroClassificacaoService cadastro;

    ClassificacaoController(NaturezaReceitaRepository naturezas, FonteRecursoRepository fontes,
                            CadastroClassificacaoService cadastro) {
        this.naturezas = naturezas;
        this.fontes = fontes;
        this.cadastro = cadastro;
    }

    @PostMapping("/naturezas-receita")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    NaturezaReceitaDto incluirNatureza(@Valid @RequestBody NaturezaRequest r) {
        boolean analitica = r.analitica() == null || r.analitica();
        return NaturezaReceitaDto.de(cadastro.incluirNatureza(r.codigo(), r.descricao(), analitica,
                r.vigenciaInicio(), r.vigenciaFim()));
    }

    @PostMapping("/fontes-recurso")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    FonteRecursoDto incluirFonte(@Valid @RequestBody FonteRequest r) {
        return FonteRecursoDto.de(cadastro.incluirFonte(r.codigo(), r.descricao()));
    }

    @PutMapping("/naturezas-receita/{id}")
    @Transactional
    NaturezaReceitaDto alterarNatureza(@PathVariable Long id, @Valid @RequestBody NaturezaRequest r) {
        boolean analitica = r.analitica() == null || r.analitica();
        return NaturezaReceitaDto.de(cadastro.alterarNatureza(id, r.codigo(), r.descricao(), analitica,
                r.vigenciaInicio(), r.vigenciaFim()));
    }

    @PutMapping("/fontes-recurso/{id}")
    @Transactional
    FonteRecursoDto alterarFonte(@PathVariable Long id, @Valid @RequestBody FonteRequest r) {
        return FonteRecursoDto.de(cadastro.alterarFonte(id, r.codigo(), r.descricao(), r.ativa() == null || r.ativa()));
    }

    @DeleteMapping("/naturezas-receita/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void excluirNatureza(@PathVariable Long id) {
        cadastro.excluirNatureza(id);
    }

    @DeleteMapping("/fontes-recurso/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void excluirFonte(@PathVariable Long id) {
        cadastro.excluirFonte(id);
    }

    record NaturezaRequest(
            @NotBlank(message = "Informe o código")
            @Pattern(regexp = "\\s*\\d{4}\\.\\d{2}\\.\\d{2}\\s*", message = "Use o formato 0000.00.00")
            String codigo,
            @NotBlank(message = "Informe a descrição") @Size(max = 300, message = "No máximo 300 caracteres")
            String descricao,
            Boolean analitica,
            @NotNull(message = "Informe o início da vigência") LocalDate vigenciaInicio,
            LocalDate vigenciaFim) {
    }

    record FonteRequest(
            @NotBlank(message = "Informe o código")
            @Pattern(regexp = "\\s*\\d{3}\\.\\d{3}\\.\\d{3}\\s*", message = "Use o formato 000.000.000")
            String codigo,
            @NotBlank(message = "Informe a descrição") @Size(max = 300, message = "No máximo 300 caracteres")
            String descricao,
            Boolean ativa) {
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
                              LocalDate vigenciaInicio, LocalDate vigenciaFim, Versao versao) {
        static NaturezaReceitaDto de(NaturezaReceita n) {
            return new NaturezaReceitaDto(n.getId(), n.getCodigo(), n.getDescricao(), n.isAnalitica(),
                    n.getVigenciaInicio(), n.getVigenciaFim(), Versao.de(n));
        }
    }

    record FonteRecursoDto(Long id, String codigo, String descricao, boolean ativa, Versao versao) {
        static FonteRecursoDto de(FonteRecurso f) {
            return new FonteRecursoDto(f.getId(), f.getCodigo(), f.getDescricao(), f.isAtiva(), Versao.de(f));
        }
    }
}
