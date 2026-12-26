package br.gov.sp.defensoria.grp.receita.api;

import br.gov.sp.defensoria.grp.comum.Versao;
import br.gov.sp.defensoria.grp.receita.aplicacao.CadastroClassificacaoService;
import br.gov.sp.defensoria.grp.receita.dominio.FonteRecurso;
import br.gov.sp.defensoria.grp.receita.dominio.NaturezaReceita;
import br.gov.sp.defensoria.grp.receita.dominio.NomenclaturaFonte;
import br.gov.sp.defensoria.grp.receita.infra.FonteRecursoRepository;
import br.gov.sp.defensoria.grp.receita.infra.NomenclaturaFonteRepository;
import br.gov.sp.defensoria.grp.receita.infra.NaturezaReceitaRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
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
    private final NomenclaturaFonteRepository nomes;
    private final CadastroClassificacaoService cadastro;

    ClassificacaoController(NaturezaReceitaRepository naturezas, FonteRecursoRepository fontes,
                            NomenclaturaFonteRepository nomes,
                            CadastroClassificacaoService cadastro) {
        this.naturezas = naturezas;
        this.fontes = fontes;
        this.nomes = nomes;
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
        return dto(cadastro.incluirFonte(r.codigo(), r.descricao()));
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
        return dto(cadastro.alterarFonte(id, r.codigo(), r.descricao(), r.ativa() == null || r.ativa(),
                r.aPartirDe(), r.motivo()));
    }

    @DeleteMapping("/fontes-recurso/{id}/mudanca-marcada")
    @Transactional
    FonteRecursoDto cancelarMudancaDaFonte(@PathVariable Long id) {
        return dto(cadastro.cancelarMudancaDaFonte(id));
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
            /** 1.760.20, como na Secretaria da Fazenda, ou o formato antigo, para as fontes que ainda o usam. */
            @Pattern(regexp = "\\s*(\\d\\.\\d{3}\\.\\d{2}|\\d{3}\\.\\d{3}\\.\\d{3})\\s*",
                    message = "Use o formato 0.000.00")
            String codigo,
            @NotBlank(message = "Informe a descrição") @Size(max = 300, message = "No máximo 300 caracteres")
            String descricao,
            Boolean ativa,
            /** Dia em que o código ou a descrição nova começa a valer; vazio, hoje. */
            LocalDate aPartirDe,
            @Size(max = 500, message = "No máximo 500 caracteres") String motivo) {
    }

    @GetMapping("/naturezas-receita")
    List<NaturezaReceitaDto> naturezas() {
        return naturezas.findAllByOrderByCodigoAsc().stream().map(NaturezaReceitaDto::de).toList();
    }

    @GetMapping("/fontes-recurso")
    List<FonteRecursoDto> fontes() {
        Map<Long, List<NomenclaturaFonte>> porFonte = nomes.findAllByOrderByInicioDesc().stream()
                .collect(Collectors.groupingBy(NomenclaturaFonte::getFonteId));
        return fontes.findAllByOrderByCodigoAsc().stream()
                .map(f -> FonteRecursoDto.de(f, porFonte.getOrDefault(f.getId(), List.of()))).toList();
    }

    private FonteRecursoDto dto(FonteRecurso f) {
        return FonteRecursoDto.de(f, nomes.findAllByFonteIdOrderByInicioDesc(f.getId()));
    }

    record NaturezaReceitaDto(Long id, String codigo, String descricao, boolean analitica,
                              LocalDate vigenciaInicio, LocalDate vigenciaFim, Versao versao) {
        static NaturezaReceitaDto de(NaturezaReceita n) {
            return new NaturezaReceitaDto(n.getId(), n.getCodigo(), n.getDescricao(), n.isAnalitica(),
                    n.getVigenciaInicio(), n.getVigenciaFim(), Versao.de(n));
        }
    }

    record NomenclaturaDto(Long id, String codigo, String descricao, LocalDate inicio, LocalDate fim, String motivo,
                           String registradoPor) {
        static NomenclaturaDto de(NomenclaturaFonte n) {
            return new NomenclaturaDto(n.getId(), n.getCodigo(), n.getDescricao(), n.getInicio(), n.getFim(),
                    n.getMotivo(), n.getCriadoPor());
        }
    }

    /** nomenclaturas: do período mais novo para o mais antigo. */
    record FonteRecursoDto(Long id, String codigo, String descricao, boolean ativa,
                           List<NomenclaturaDto> nomenclaturas, Versao versao) {
        static FonteRecursoDto de(FonteRecurso f, List<NomenclaturaFonte> nomes) {
            return new FonteRecursoDto(f.getId(), f.getCodigo(), f.getDescricao(), f.isAtiva(),
                    nomes.stream().map(NomenclaturaDto::de).toList(), Versao.de(f));
        }
    }
}
