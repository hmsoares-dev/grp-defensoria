package br.gov.sp.defensoria.grp.tabelas.api;

import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.Versao;
import br.gov.sp.defensoria.grp.tabelas.dominio.PeriodoVigencia;
import br.gov.sp.defensoria.grp.tabelas.dominio.TipoTabela;
import br.gov.sp.defensoria.grp.tabelas.infra.ItemTabelaRepository;
import br.gov.sp.defensoria.grp.tabelas.infra.PeriodoVigenciaRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Períodos de vigência: faixas de dias do alerta de vencimento e os e-mails avisados, por módulo. */
@RestController
@RequestMapping("/api/v1/tabelas/periodos-vigencia")
class PeriodoVigenciaController {

    private static final Pattern EMAIL = Pattern.compile("^[^@\\s,;]+@[^@\\s,;]+\\.[^@\\s,;]+$");

    private final PeriodoVigenciaRepository periodos;
    private final ItemTabelaRepository itens;

    PeriodoVigenciaController(PeriodoVigenciaRepository periodos, ItemTabelaRepository itens) {
        this.periodos = periodos;
        this.itens = itens;
    }

    record PeriodoDto(Long id, Long moduloId, String modulo, int diasDe, int diasAte, List<String> emails, boolean ativo, Versao versao) {
    }

    record PeriodoRequest(
            @NotNull(message = "Informe o módulo") Long moduloId,
            @NotNull(message = "Informe o início da faixa") @Min(value = 0, message = "Use 0 ou mais dias") Integer diasDe,
            @NotNull(message = "Informe o fim da faixa") @Min(value = 0, message = "Use 0 ou mais dias") Integer diasAte,
            @NotBlank(message = "Informe ao menos um e-mail") @Size(max = 2000, message = "No máximo 2000 caracteres")
            String emails,
            Boolean ativo) {
    }

    @GetMapping
    @Transactional(readOnly = true)
    List<PeriodoDto> listar() {
        var modulos = itens.findAllByTipoOrderByDescricaoAsc(TipoTabela.MODULO).stream()
                .collect(Collectors.toMap(i -> i.getId(), i -> i.getDescricao()));
        return periodos.findAll().stream()
                .map(p -> new PeriodoDto(p.getId(), p.getModuloId(), modulos.get(p.getModuloId()), p.getDiasDe(),
                        p.getDiasAte(), List.of(p.getEmails().split(",")), p.isAtivo(), Versao.de(p)))
                .sorted(Comparator.comparing((PeriodoDto p) -> p.modulo() == null ? "" : p.modulo())
                        .thenComparingInt(PeriodoDto::diasDe))
                .toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    PeriodoDto incluir(@Valid @RequestBody PeriodoRequest r) {
        PeriodoVigencia p = new PeriodoVigencia();
        preencher(p, r);
        periodos.save(p);
        return listar().stream().filter(d -> d.id().equals(p.getId())).findFirst().orElseThrow();
    }

    @PutMapping("/{id}")
    @Transactional
    PeriodoDto alterar(@PathVariable Long id, @Valid @RequestBody PeriodoRequest r) {
        PeriodoVigencia p = periodos.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Período não encontrado."));
        preencher(p, r);
        periodos.flush();
        return listar().stream().filter(d -> d.id().equals(id)).findFirst().orElseThrow();
    }

    private void preencher(PeriodoVigencia p, PeriodoRequest r) {
        itens.findById(r.moduloId()).orElseThrow(() -> new RegraNegocioException("Módulo não encontrado."))
                .exigirTipo(TipoTabela.MODULO);
        if (r.diasAte() < r.diasDe()) {
            throw new RegraNegocioException("O fim da faixa deve ser maior ou igual ao início.");
        }
        List<String> emails = Arrays.stream(r.emails().split("[,;\\s]+"))
                .map(String::trim).filter(e -> !e.isEmpty()).map(e -> e.toLowerCase(Locale.ROOT)).distinct().toList();
        if (emails.isEmpty()) {
            throw new RegraNegocioException("Informe ao menos um e-mail.");
        }
        emails.stream().filter(e -> !EMAIL.matcher(e).matches()).findFirst().ifPresent(e -> {
            throw new RegraNegocioException("E-mail inválido: " + e + ".");
        });
        p.alterar(r.moduloId(), r.diasDe(), r.diasAte(), String.join(",", emails), r.ativo() == null || r.ativo());
    }
}
