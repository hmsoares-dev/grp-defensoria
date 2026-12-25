package br.gov.sp.defensoria.grp.receita.api;

import br.gov.sp.defensoria.grp.receita.aplicacao.PrevisaoReceitaService;
import br.gov.sp.defensoria.grp.receita.aplicacao.PrevisaoReceitaService.Comparativo;
import br.gov.sp.defensoria.grp.receita.aplicacao.PrevisaoReceitaService.LinhaComparativo;
import br.gov.sp.defensoria.grp.receita.aplicacao.PrevisaoReceitaService.NovaPrevisao;
import br.gov.sp.defensoria.grp.receita.aplicacao.PrevisaoReceitaService.NovaRevisao;
import br.gov.sp.defensoria.grp.receita.dominio.PrevisaoReceita;
import br.gov.sp.defensoria.grp.receita.dominio.RevisaoPrevisao;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Receita prevista (valor inicial da LOA + revisões) e comparativo previsto x realizado. */
@RestController
@RequestMapping("/api/v1/previsoes-receita")
class PrevisaoReceitaController {

    private final PrevisaoReceitaService servico;

    PrevisaoReceitaController(PrevisaoReceitaService servico) {
        this.servico = servico;
    }

    record PrevisaoRequest(
            @NotNull(message = "Informe a Unidade Gestora") Long unidadeGestoraId,
            @NotNull(message = "Informe o exercício")
            @Min(value = 2000, message = "Exercício inválido") @Max(value = 2100, message = "Exercício inválido")
            Integer exercicio,
            @NotNull(message = "Informe a natureza de receita") Long naturezaId,
            @NotNull(message = "Informe a fonte de recurso") Long fonteId,
            @NotNull(message = "Informe os valores mensais da LOA")
            @Size(min = 12, max = 12, message = "Informe os valores dos 12 meses") List<@NotNull(message = "Informe o valor de todos os meses")
            @DecimalMin(value = "0.00", message = "O valor não pode ser negativo")
            @Digits(integer = 13, fraction = 2, message = "Valor com no máximo 2 casas decimais") BigDecimal> valoresMensais,
            @Size(max = 120, message = "Máximo de 120 caracteres") String atoLoa) {
    }

    record RevisaoRequest(
            @NotNull(message = "Informe a data da revisão") LocalDate dataRevisao,
            @NotNull(message = "Informe os novos valores mensais")
            @Size(min = 12, max = 12, message = "Informe os valores dos 12 meses") List<@NotNull(message = "Informe o valor de todos os meses")
            @DecimalMin(value = "0.00", message = "O valor não pode ser negativo")
            @Digits(integer = 13, fraction = 2, message = "Valor com no máximo 2 casas decimais") BigDecimal> valoresMensais,
            @Size(max = 120, message = "Máximo de 120 caracteres") String ato,
            @NotBlank(message = "Informe a justificativa")
            @Size(max = 500, message = "Máximo de 500 caracteres") String justificativa) {
    }

    record Ref(Long id, String codigo, String descricao) {
    }

    record RevisaoDto(Long id, int numero, LocalDate dataRevisao, BigDecimal valorAnterior, BigDecimal valorRevisado,
                      BigDecimal diferenca, List<BigDecimal> meses, String ato, String justificativa,
                      Instant criadoEm, String criadoPor) {
        static RevisaoDto de(RevisaoPrevisao r) {
            return new RevisaoDto(r.getId(), r.getNumero(), r.getDataRevisao(), r.getValorAnterior(),
                    r.getValorRevisado(), r.getDiferenca(), r.getMeses().valores(), r.getAto(), r.getJustificativa(),
                    r.getCriadoEm(), r.getCriadoPor());
        }
    }

    record PrevisaoDto(Long id, Ref unidadeGestora, int exercicio, Ref natureza, Ref fonte,
                       BigDecimal valorInicial, String atoLoa, BigDecimal valorAtual, int quantidadeRevisoes,
                       List<BigDecimal> mesesIniciais, List<BigDecimal> mesesAtuais,
                       Instant criadoEm, String criadoPor) {
        static PrevisaoDto de(PrevisaoReceita p) {
            return new PrevisaoDto(p.getId(), refUg(p), p.getExercicio(), refNatureza(p), refFonte(p), p.getValorInicial(),
                    p.getAtoLoa(), p.getValorAtual(), p.getRevisoes().size(), p.getMesesIniciais().valores(),
                    p.getMesesAtuais().valores(), p.getCriadoEm(), p.getCriadoPor());
        }
    }

    record PrevisaoDetalheDto(PrevisaoDto previsao, List<RevisaoDto> revisoes) {
        static PrevisaoDetalheDto de(PrevisaoReceita p) {
            return new PrevisaoDetalheDto(PrevisaoDto.de(p), p.getRevisoes().stream().map(RevisaoDto::de).toList());
        }
    }

    record ListaDto(List<PrevisaoDto> itens, BigDecimal totalInicial, BigDecimal totalAtual) {
    }

    record LinhaComparativoDto(Ref unidadeGestora, Ref natureza, Ref fonte, BigDecimal previstoInicial,
                               BigDecimal previstoAtualizado, BigDecimal realizado, BigDecimal diferenca,
                               BigDecimal percentualRealizado) {
        static LinhaComparativoDto de(LinhaComparativo l) {
            var u = l.unidadeGestora();
            var n = l.natureza();
            var f = l.fonte();
            return new LinhaComparativoDto(new Ref(u.getId(), u.getCodigo(), u.getNome()),
                    new Ref(n.getId(), n.getCodigo(), n.getDescricao()),
                    new Ref(f.getId(), f.getCodigo(), f.getDescricao()),
                    l.previstoInicial(), l.previstoAtualizado(), l.realizado(), l.diferenca(), l.percentualRealizado());
        }
    }

    record ComparativoDto(int exercicio, LocalDate ate, List<LinhaComparativoDto> linhas,
                          BigDecimal totalPrevistoInicial, BigDecimal totalPrevistoAtualizado,
                          BigDecimal totalRealizado, BigDecimal totalDiferenca, BigDecimal percentualRealizado,
                          BigDecimal totalBruto, BigDecimal totalRestituicoes, BigDecimal totalDeducoes,
                          BigDecimal totalTransferencias) {
        static ComparativoDto de(Comparativo c) {
            return new ComparativoDto(c.exercicio(), c.ate(), c.linhas().stream().map(LinhaComparativoDto::de).toList(),
                    c.totalPrevistoInicial(), c.totalPrevistoAtualizado(), c.totalRealizado(), c.totalDiferenca(),
                    c.percentualRealizado(), c.totalBruto(), c.totalRestituicoes(), c.totalDeducoes(),
                    c.totalTransferencias());
        }
    }

    private static Ref refUg(PrevisaoReceita p) {
        var u = p.getUnidadeGestora();
        return new Ref(u.getId(), u.getCodigo(), u.getNome());
    }

    private static Ref refNatureza(PrevisaoReceita p) {
        var n = p.getNatureza();
        return new Ref(n.getId(), n.getCodigo(), n.getDescricao());
    }

    private static Ref refFonte(PrevisaoReceita p) {
        var f = p.getFonte();
        return new Ref(f.getId(), f.getCodigo(), f.getDescricao());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    PrevisaoDto incluir(@Valid @RequestBody PrevisaoRequest r) {
        return PrevisaoDto.de(servico.incluir(new NovaPrevisao(r.unidadeGestoraId(), r.exercicio(), r.naturezaId(),
                r.fonteId(), r.valoresMensais(), r.atoLoa())));
    }

    @PostMapping("/{id}/revisoes")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    PrevisaoDetalheDto revisar(@PathVariable Long id, @Valid @RequestBody RevisaoRequest r) {
        RevisaoPrevisao revisao = servico.revisar(id, new NovaRevisao(r.dataRevisao(), r.valoresMensais(), r.ato(),
                r.justificativa()));
        return PrevisaoDetalheDto.de(revisao.getPrevisao());
    }

    /** Só o Administrador Geral. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void excluir(@PathVariable Long id) {
        servico.excluir(id);
    }

    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    PrevisaoDetalheDto buscar(@PathVariable Long id) {
        return PrevisaoDetalheDto.de(servico.buscar(id));
    }

    @GetMapping
    @Transactional(readOnly = true)
    ListaDto listar(@RequestParam int exercicio, @RequestParam(required = false) Long unidadeGestoraId) {
        List<PrevisaoDto> itens = servico.doExercicio(exercicio, unidadeGestoraId).stream().map(PrevisaoDto::de).toList();
        return new ListaDto(itens,
                itens.stream().map(PrevisaoDto::valorInicial).reduce(BigDecimal.ZERO, BigDecimal::add),
                itens.stream().map(PrevisaoDto::valorAtual).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    @GetMapping("/comparativo")
    @Transactional(readOnly = true)
    ComparativoDto comparativo(@RequestParam int exercicio, @RequestParam(required = false) Long unidadeGestoraId,
                               @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
                               LocalDate ate) {
        return ComparativoDto.de(servico.comparativo(exercicio, unidadeGestoraId, ate));
    }

    @GetMapping("/comparativo-mensal")
    @Transactional(readOnly = true)
    PrevisaoReceitaService.ComparativoMensal comparativoMensal(
            @RequestParam int exercicio, @RequestParam(required = false) Long unidadeGestoraId,
            @RequestParam(required = false) Long naturezaId, @RequestParam(required = false) Long fonteId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate) {
        return servico.comparativoMensal(exercicio, unidadeGestoraId, naturezaId, fonteId, ate);
    }
}
