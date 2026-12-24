package br.gov.sp.defensoria.grp.receita.api;

import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.Versao;
import br.gov.sp.defensoria.grp.receita.dominio.FiltroReceita;
import br.gov.sp.defensoria.grp.receita.dominio.FonteRecurso;
import br.gov.sp.defensoria.grp.receita.dominio.NaturezaReceita;
import br.gov.sp.defensoria.grp.receita.infra.FiltroReceitaRepository;
import br.gov.sp.defensoria.grp.receita.infra.FonteRecursoRepository;
import br.gov.sp.defensoria.grp.receita.infra.NaturezaReceitaRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Filtros de receita (módulo Tabelas, só Administrador). */
@RestController
@RequestMapping("/api/v1/tabelas/filtros-receita")
class FiltroReceitaController {

    private final FiltroReceitaRepository filtros;
    private final FonteRecursoRepository fontes;
    private final NaturezaReceitaRepository naturezas;

    FiltroReceitaController(FiltroReceitaRepository filtros, FonteRecursoRepository fontes,
                            NaturezaReceitaRepository naturezas) {
        this.filtros = filtros;
        this.fontes = fontes;
        this.naturezas = naturezas;
    }

    record ParDto(Long fonteId, String fonteCodigo, String fonteDescricao,
                  Long naturezaId, String naturezaCodigo, String naturezaDescricao) {
    }

    record FiltroDto(Long id, String nome, boolean ativo, List<ParDto> pares, Versao versao) {
    }

    record ParRequest(@NotNull(message = "Informe a fonte") Long fonteId,
                      @NotNull(message = "Informe a natureza") Long naturezaId) {
    }

    record FiltroRequest(
            @NotBlank(message = "Informe o nome") @Size(max = 100, message = "Nome: no máximo 100 caracteres") String nome,
            Boolean ativo,
            @NotEmpty(message = "Inclua ao menos um par de fonte e natureza") List<@Valid ParRequest> pares) {
    }

    @GetMapping
    @Transactional(readOnly = true)
    List<FiltroDto> listar() {
        return paraDto(filtros.findAllByOrderByNomeAsc());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    FiltroDto incluir(@Valid @RequestBody FiltroRequest r) {
        FiltroReceita f = new FiltroReceita();
        preencher(f, r);
        return paraDto(List.of(filtros.save(f))).getFirst();
    }

    @PutMapping("/{id}")
    @Transactional
    FiltroDto alterar(@PathVariable Long id, @Valid @RequestBody FiltroRequest r) {
        FiltroReceita f = filtros.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Filtro não encontrado."));
        preencher(f, r);
        return paraDto(List.of(f)).getFirst();
    }

    /** O filtro só agrupa fontes e naturezas para pesquisa: excluí-lo não mexe em lançamento nenhum. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void excluir(@PathVariable Long id) {
        filtros.delete(filtros.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Filtro não encontrado.")));
    }

    private void preencher(FiltroReceita f, FiltroRequest r) {
        String nome = r.nome().trim();
        filtros.findByNomeIgnoreCase(nome).filter(o -> !Objects.equals(o.getId(), f.getId())).ifPresent(o -> {
            throw new RegraNegocioException("Já existe um filtro com o nome \"" + nome + "\".");
        });
        Set<FiltroReceita.Par> pares = r.pares().stream()
                .map(p -> new FiltroReceita.Par(p.fonteId(), p.naturezaId())).collect(Collectors.toSet());
        var idsFontes = pares.stream().map(FiltroReceita.Par::fonteId).collect(Collectors.toSet());
        var idsNaturezas = pares.stream().map(FiltroReceita.Par::naturezaId).collect(Collectors.toSet());
        if (fontes.findAllById(idsFontes).size() != idsFontes.size()) {
            throw new RegraNegocioException("Fonte de recurso não encontrada.");
        }
        if (naturezas.findAllById(idsNaturezas).size() != idsNaturezas.size()) {
            throw new RegraNegocioException("Natureza de receita não encontrada.");
        }
        f.alterar(nome, r.ativo() == null || r.ativo(), pares);
    }

    private List<FiltroDto> paraDto(List<FiltroReceita> lista) {
        Map<Long, FonteRecurso> fs = fontes.findAll().stream()
                .collect(Collectors.toMap(FonteRecurso::getId, Function.identity()));
        Map<Long, NaturezaReceita> ns = naturezas.findAll().stream()
                .collect(Collectors.toMap(NaturezaReceita::getId, Function.identity()));
        return lista.stream().map(f -> new FiltroDto(f.getId(), f.getNome(), f.isAtivo(), f.getPares().stream()
                .map(p -> {
                    FonteRecurso fo = fs.get(p.fonteId());
                    NaturezaReceita na = ns.get(p.naturezaId());
                    return new ParDto(p.fonteId(), fo.getCodigo(), fo.getDescricao(),
                            p.naturezaId(), na.getCodigo(), na.getDescricao());
                })
                .sorted(Comparator.comparing(ParDto::fonteCodigo).thenComparing(ParDto::naturezaCodigo))
                .toList(), Versao.de(f))).toList();
    }
}
