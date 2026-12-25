package br.gov.sp.defensoria.grp.receita.api;

import br.gov.sp.defensoria.grp.comum.Versao;
import br.gov.sp.defensoria.grp.receita.aplicacao.ArrecadacaoService;
import br.gov.sp.defensoria.grp.receita.aplicacao.ArrecadacaoService.NovaArrecadacao;
import br.gov.sp.defensoria.grp.receita.dominio.Arrecadacao;
import br.gov.sp.defensoria.grp.receita.dominio.SituacaoArrecadacao;
import br.gov.sp.defensoria.grp.receita.dominio.TipoDocumento;
import br.gov.sp.defensoria.grp.receita.infra.ArrecadacaoRepository;
import br.gov.sp.defensoria.grp.receita.infra.TotalizadorArrecadacao;
import jakarta.persistence.criteria.Predicate;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.security.Principal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Cadastro e pesquisa de receitas arrecadadas. */
@RestController
@RequestMapping("/api/v1/arrecadacoes")
class ArrecadacaoController {

    private final ArrecadacaoService servico;
    private final ArrecadacaoRepository repositorio;
    private final TotalizadorArrecadacao totalizador;

    ArrecadacaoController(ArrecadacaoService servico, ArrecadacaoRepository repositorio,
                          TotalizadorArrecadacao totalizador) {
        this.servico = servico;
        this.repositorio = repositorio;
        this.totalizador = totalizador;
    }

    record ArrecadacaoRequest(
            @NotNull(message = "Informe a Unidade Gestora") Long unidadeGestoraId,
            @NotNull(message = "Informe a data do crédito") LocalDate dataCredito,
            @Min(value = 1, message = "Mês inválido") @Max(value = 12, message = "Mês inválido") Integer competencia,
            @NotNull(message = "Informe a natureza de receita") Long naturezaId,
            @NotNull(message = "Informe a fonte de recurso") Long fonteId,
            @NotNull(message = "Informe o valor")
            @DecimalMin(value = "0.01", message = "O valor deve ser maior que zero")
            @Digits(integer = 13, fraction = 2, message = "Valor com no máximo 2 casas decimais") BigDecimal valor,
            @NotNull(message = "Informe o tipo de documento") TipoDocumento tipoDocumento,
            @Size(max = 60, message = "Máximo de 60 caracteres") String numeroDocumento,
            @Size(max = 500, message = "Máximo de 500 caracteres") String historico,
            Boolean confirmarRepetida) {
    }

    record EstornoRequest(@NotBlank(message = "Informe o motivo do estorno")
                          @Size(max = 500, message = "Máximo de 500 caracteres") String motivo) {
    }

    record ExclusaoRequest(@NotBlank(message = "Informe o motivo da exclusão")
                           @Size(max = 500, message = "Máximo de 500 caracteres") String motivo) {
    }

    record Ref(Long id, String codigo, String descricao) {
    }

    record ArrecadacaoDto(Long id, Ref unidadeGestora, int exercicio, int competencia, LocalDate dataCredito,
                          Ref natureza, Ref fonte, BigDecimal valor, TipoDocumento tipoDocumento,
                          String numeroDocumento, String historico, String origem, SituacaoArrecadacao situacao,
                          Instant estornadoEm, String estornadoPor, String motivoEstorno,
                          Instant criadoEm, String criadoPor, Versao versao) {
        static ArrecadacaoDto de(Arrecadacao a) {
            var ug = a.getUnidadeGestora();
            var n = a.getNatureza();
            var f = a.getFonte();
            return new ArrecadacaoDto(a.getId(), new Ref(ug.getId(), ug.getCodigo(), ug.getNome()),
                    a.getExercicio(), a.getCompetencia(), a.getDataCredito(),
                    new Ref(n.getId(), n.getCodigo(), n.getDescricao()),
                    new Ref(f.getId(), f.getCodigo(), f.getDescricao()),
                    a.getValor(), a.getTipoDocumento(), a.getNumeroDocumento(), a.getHistorico(), a.getOrigem(),
                    a.getSituacao(), a.getEstornadoEm(), a.getEstornadoPor(), a.getMotivoEstorno(),
                    a.getCriadoEm(), a.getCriadoPor(), Versao.de(a));
        }
    }

    /** Item do histórico de exclusões: os dados originais do lançamento e a trilha da exclusão. */
    record ExclusaoDto(ArrecadacaoDto lancamento, SituacaoArrecadacao situacaoAnterior,
                       Instant excluidoEm, String excluidoPor, String motivo) {
        static ExclusaoDto de(Arrecadacao a) {
            return new ExclusaoDto(ArrecadacaoDto.de(a), a.getSituacaoAnteriorExclusao(),
                    a.getExcluidoEm(), a.getExcluidoPor(), a.getMotivoExclusao());
        }
    }

    record PaginaExclusoesDto(List<ExclusaoDto> itens, long total, int pagina, int tamanho) {
    }

    record PaginaDto(List<ArrecadacaoDto> itens, long total, int pagina, int tamanho, BigDecimal totalValor) {
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    ArrecadacaoDto registrar(@Valid @RequestBody ArrecadacaoRequest r) {
        return ArrecadacaoDto.de(servico.registrar(dados(r)));
    }

    private static NovaArrecadacao dados(ArrecadacaoRequest r) {
        return new NovaArrecadacao(r.unidadeGestoraId(), r.dataCredito(),
                r.competencia(), r.naturezaId(), r.fonteId(), r.valor(), r.tipoDocumento(), r.numeroDocumento(),
                r.historico(), Boolean.TRUE.equals(r.confirmarRepetida()));
    }

    /** Corrigir receita já lançada: só o Administrador Geral. */
    @PutMapping("/{id}")
    @Transactional
    ArrecadacaoDto alterar(@PathVariable Long id, @Valid @RequestBody ArrecadacaoRequest r) {
        return ArrecadacaoDto.de(servico.alterar(id, dados(r)));
    }

    @PostMapping("/{id}/estorno")
    @Transactional
    ArrecadacaoDto estornar(@PathVariable Long id, @Valid @RequestBody EstornoRequest r, Principal usuario) {
        return ArrecadacaoDto.de(servico.estornar(id, r.motivo(), usuario == null ? "local" : usuario.getName()));
    }

    /** Tarefa "Exclusão de lançamentos" (ver RegrasDeAcesso). O lançamento sai das telas e fica no histórico de exclusões. */
    @PostMapping("/{id}/exclusao")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void excluir(@PathVariable Long id, @Valid @RequestBody ExclusaoRequest r, Principal usuario) {
        servico.excluir(id, r.motivo(), usuario == null ? "local" : usuario.getName());
    }

    /** Histórico de exclusões, mais recentes primeiro. */
    @GetMapping("/exclusoes")
    @Transactional(readOnly = true)
    PaginaExclusoesDto exclusoes(@RequestParam(defaultValue = "0") int pagina,
                                 @RequestParam(defaultValue = "20") int tamanho) {
        Specification<Arrecadacao> excluidas = (raiz, consulta, cb) ->
                cb.equal(raiz.get("situacao"), SituacaoArrecadacao.EXCLUIDA);
        Page<Arrecadacao> pag = repositorio.findAll(excluidas, PageRequest.of(Math.max(pagina, 0),
                Math.clamp(tamanho, 1, 100), Sort.by(Sort.Order.desc("excluidoEm"), Sort.Order.desc("id"))));
        return new PaginaExclusoesDto(pag.getContent().stream().map(ExclusaoDto::de).toList(),
                pag.getTotalElements(), pag.getNumber(), pag.getSize());
    }

    @GetMapping("/{id:\\d+}")
    @Transactional(readOnly = true)
    ArrecadacaoDto buscar(@PathVariable Long id) {
        return ArrecadacaoDto.de(servico.buscar(id));
    }

    @GetMapping
    @Transactional(readOnly = true)
    PaginaDto pesquisar(@RequestParam(required = false) Long unidadeGestoraId,
                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicio,
                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fim,
                        @RequestParam(required = false) Long naturezaId,
                        @RequestParam(required = false) Long fonteId,
                        @RequestParam(required = false) SituacaoArrecadacao situacao,
                        @RequestParam(defaultValue = "0") int pagina,
                        @RequestParam(defaultValue = "20") int tamanho) {
        Specification<Arrecadacao> filtro = (raiz, consulta, cb) -> {
            List<Predicate> p = new ArrayList<>();
            // excluídas nunca aparecem na pesquisa, só no histórico de exclusões
            p.add(cb.notEqual(raiz.get("situacao"), SituacaoArrecadacao.EXCLUIDA));
            if (unidadeGestoraId != null) p.add(cb.equal(raiz.get("unidadeGestora").get("id"), unidadeGestoraId));
            if (inicio != null) p.add(cb.greaterThanOrEqualTo(raiz.get("dataCredito"), inicio));
            if (fim != null) p.add(cb.lessThanOrEqualTo(raiz.get("dataCredito"), fim));
            if (naturezaId != null) p.add(cb.equal(raiz.get("natureza").get("id"), naturezaId));
            if (fonteId != null) p.add(cb.equal(raiz.get("fonte").get("id"), fonteId));
            if (situacao != null) p.add(cb.equal(raiz.get("situacao"), situacao));
            return cb.and(p.toArray(Predicate[]::new));
        };
        int tam = Math.clamp(tamanho, 1, 100);
        Page<Arrecadacao> pag = repositorio.findAll(filtro,
                PageRequest.of(Math.max(pagina, 0), tam, Sort.by(Sort.Order.desc("dataCredito"), Sort.Order.desc("id"))));
        BigDecimal total = totalizador.somar(filtro);
        return new PaginaDto(pag.getContent().stream().map(ArrecadacaoDto::de).toList(),
                pag.getTotalElements(), pag.getNumber(), pag.getSize(), total);
    }
}
