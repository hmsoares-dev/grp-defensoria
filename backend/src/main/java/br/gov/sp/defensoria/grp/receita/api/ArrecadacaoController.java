package br.gov.sp.defensoria.grp.receita.api;

import br.gov.sp.defensoria.grp.comum.Versao;
import br.gov.sp.defensoria.grp.receita.aplicacao.ArrecadacaoService;
import br.gov.sp.defensoria.grp.receita.aplicacao.ArrecadacaoService.NovaArrecadacao;
import br.gov.sp.defensoria.grp.receita.dominio.Arrecadacao;
import br.gov.sp.defensoria.grp.receita.dominio.MovimentoReceita;
import br.gov.sp.defensoria.grp.receita.dominio.SituacaoArrecadacao;
import br.gov.sp.defensoria.grp.receita.dominio.TipoDocumento;
import br.gov.sp.defensoria.grp.receita.dominio.TipoLancamento;
import br.gov.sp.defensoria.grp.receita.infra.ArrecadacaoRepository;
import br.gov.sp.defensoria.grp.receita.infra.MovimentoReceitaRepository;
import br.gov.sp.defensoria.grp.receita.infra.TotalizadorArrecadacao;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Path;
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
    private final MovimentoReceitaRepository movimentos;
    private final TotalizadorArrecadacao totalizador;

    ArrecadacaoController(ArrecadacaoService servico, ArrecadacaoRepository repositorio,
                          MovimentoReceitaRepository movimentos, TotalizadorArrecadacao totalizador) {
        this.servico = servico;
        this.repositorio = repositorio;
        this.movimentos = movimentos;
        this.totalizador = totalizador;
    }

    record ArrecadacaoRequest(
            TipoLancamento tipo,
            @NotNull(message = "Informe a Unidade Gestora") Long unidadeGestoraId,
            @NotNull(message = "Informe a data do crédito") LocalDate dataCredito,
            @Min(value = 1, message = "Mês inválido") @Max(value = 12, message = "Mês inválido") Integer competencia,
            /** Obrigatória na receita e ignorada na transferência do Tesouro. */
            Long naturezaId,
            @NotNull(message = "Informe a fonte de recurso") Long fonteId,
            @NotNull(message = "Informe o valor")
            @DecimalMin(value = "0.01", message = "O valor deve ser maior que zero")
            @Digits(integer = 13, fraction = 2, message = "Valor com no máximo 2 casas decimais") BigDecimal valor,
            @NotNull(message = "Informe o tipo de documento") TipoDocumento tipoDocumento,
            @Size(max = 60, message = "Máximo de 60 caracteres") String numeroDocumento,
            @Size(max = 500, message = "Máximo de 500 caracteres") String historico,
            Boolean confirmarRepetida) {
    }

    record MovimentoRequest(
            @NotNull(message = "Informe o tipo do lançamento") MovimentoReceita.Tipo tipo,
            @NotNull(message = "Informe a data") LocalDate data,
            @Min(value = 1, message = "Mês inválido") @Max(value = 12, message = "Mês inválido") Integer competencia,
            @NotNull(message = "Informe o valor")
            @DecimalMin(value = "0.01", message = "O valor deve ser maior que zero")
            @Digits(integer = 13, fraction = 2, message = "Valor com no máximo 2 casas decimais") BigDecimal valor,
            @Size(max = 60, message = "Máximo de 60 caracteres") String numeroDocumento,
            @NotBlank(message = "Informe o motivo")
            @Size(max = 500, message = "Máximo de 500 caracteres") String motivo) {
    }

    record MovimentoDto(Long id, MovimentoReceita.Tipo tipo, LocalDate data, int exercicio, int competencia,
                        boolean diminuiReceita, BigDecimal valor, String numeroDocumento, String motivo, String registradoPor,
                        Instant registradoEm) {
        static MovimentoDto de(MovimentoReceita m) {
            return new MovimentoDto(m.getId(), m.getTipo(), m.getData(), m.getExercicio(), m.getCompetencia(),
                    m.isDiminuiReceita(), m.getValor(), m.getNumeroDocumento(), m.getMotivo(), m.getCriadoPor(), m.getCriadoEm());
        }
    }

    record LinhaMovimentoDto(MovimentoDto movimento, ArrecadacaoDto lancamento) {
    }

    record PaginaMovimentosDto(List<LinhaMovimentoDto> itens, long total, int pagina, int tamanho) {
    }

    record ExclusaoRequest(@NotBlank(message = "Informe o motivo da exclusão")
                           @Size(max = 500, message = "Máximo de 500 caracteres") String motivo) {
    }

    record Ref(Long id, String codigo, String descricao) {
    }

    record ArrecadacaoDto(Long id, TipoLancamento tipo, Ref unidadeGestora, int exercicio, int competencia, LocalDate dataCredito,
                          Ref natureza, Ref fonte, BigDecimal valor, BigDecimal valorDevolvido,
                          BigDecimal valorLiquido, TipoDocumento tipoDocumento,
                          String numeroDocumento, String historico, String origem, SituacaoArrecadacao situacao,
                          Instant estornadoEm, String estornadoPor, String motivoEstorno,
                          Instant criadoEm, String criadoPor, Versao versao) {
        static ArrecadacaoDto de(Arrecadacao a) {
            var ug = a.getUnidadeGestora();
            var n = a.getNatureza();
            var f = a.getFonte();
            return new ArrecadacaoDto(a.getId(), a.getTipo(), new Ref(ug.getId(), ug.getCodigo(), ug.getNome()),
                    a.getExercicio(), a.getCompetencia(), a.getDataCredito(),
                    n == null ? null : new Ref(n.getId(), n.getCodigo(), n.getDescricao()),
                    new Ref(f.getId(), f.getCodigo(), f.getDescricao()),
                    a.getValor(), a.getValorDevolvido(), a.getValorLiquido(), a.getTipoDocumento(), a.getNumeroDocumento(), a.getHistorico(), a.getOrigem(),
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

    /**
     * totalValor é a receita líquida: o que entrou no período menos os estornos, restituições e deduções feitos no
     * período. As transferências do Tesouro, também líquidas, ficam à parte.
     */
    record PaginaDto(List<ArrecadacaoDto> itens, long total, int pagina, int tamanho, BigDecimal totalValor,
                     BigDecimal totalRecebido, BigDecimal totalDevolvido, BigDecimal totalTransferencias) {
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    ArrecadacaoDto registrar(@Valid @RequestBody ArrecadacaoRequest r) {
        return ArrecadacaoDto.de(servico.registrar(dados(r)));
    }

    private static NovaArrecadacao dados(ArrecadacaoRequest r) {
        return new NovaArrecadacao(r.tipo(), r.unidadeGestoraId(), r.dataCredito(),
                r.competencia(), r.naturezaId(), r.fonteId(), r.valor(), r.tipoDocumento(), r.numeroDocumento(),
                r.historico(), Boolean.TRUE.equals(r.confirmarRepetida()));
    }

    /** Corrigir receita já lançada: só o Administrador Geral. */
    @PutMapping("/{id}")
    @Transactional
    ArrecadacaoDto alterar(@PathVariable Long id, @Valid @RequestBody ArrecadacaoRequest r) {
        return ArrecadacaoDto.de(servico.alterar(id, dados(r)));
    }

    /** Estorno, restituição ou dedução, no todo ou em parte. */
    @PostMapping("/{id}/movimentos")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    ArrecadacaoDto movimentar(@PathVariable Long id, @Valid @RequestBody MovimentoRequest r, Principal usuario) {
        return ArrecadacaoDto.de(servico.movimentar(id, new MovimentoReceita.Dados(r.tipo(), r.data(), r.competencia(),
                r.valor(), r.numeroDocumento(), r.motivo()), usuario == null ? "local" : usuario.getName())
                .getArrecadacao());
    }

    @GetMapping("/{id:\\d+}/movimentos")
    @Transactional(readOnly = true)
    List<MovimentoDto> movimentosDe(@PathVariable Long id) {
        return servico.movimentos(id).stream().map(MovimentoDto::de).toList();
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
    PaginaDto pesquisar(@RequestParam(required = false) TipoLancamento tipo,
                        @RequestParam(required = false) Long unidadeGestoraId,
                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicio,
                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fim,
                        @RequestParam(required = false) Long naturezaId,
                        @RequestParam(required = false) Long fonteId,
                        @RequestParam(required = false) SituacaoArrecadacao situacao,
                        @RequestParam(defaultValue = "0") int pagina,
                        @RequestParam(defaultValue = "20") int tamanho) {
        Filtro f = new Filtro(tipo, unidadeGestoraId, inicio, fim, naturezaId, fonteId, situacao);
        Specification<Arrecadacao> receitas = (raiz, consulta, cb) -> f.condicao(cb, raiz, raiz.get("dataCredito"));
        Page<Arrecadacao> pag = repositorio.findAll(receitas, paginar(pagina, tamanho, "dataCredito"));
        Specification<MovimentoReceita> saidas = f.movimentos(null, "dataEfeito");
        BigDecimal recebido = totalizador.recebido(receitas, TipoLancamento.RECEITA);
        BigDecimal devolvido = totalizador.devolvido(saidas, TipoLancamento.RECEITA);
        BigDecimal transferido = totalizador.recebido(receitas, TipoLancamento.TRANSFERENCIA_TESOURO)
                .subtract(totalizador.devolvido(saidas, TipoLancamento.TRANSFERENCIA_TESOURO));
        return new PaginaDto(pag.getContent().stream().map(ArrecadacaoDto::de).toList(), pag.getTotalElements(),
                pag.getNumber(), pag.getSize(), recebido.subtract(devolvido), recebido, devolvido, transferido);
    }

    /** Estornos, restituições e deduções pela data deles, inclusive os de receitas de outros meses. */
    @GetMapping("/movimentos")
    @Transactional(readOnly = true)
    PaginaMovimentosDto movimentos(@RequestParam(required = false) TipoLancamento tipo,
                                   @RequestParam(required = false) MovimentoReceita.Tipo tipoMovimento,
                                   @RequestParam(required = false) Long unidadeGestoraId,
                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicio,
                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fim,
                                   @RequestParam(required = false) Long naturezaId,
                                   @RequestParam(required = false) Long fonteId,
                                   @RequestParam(required = false) SituacaoArrecadacao situacao,
                                   @RequestParam(defaultValue = "0") int pagina,
                                   @RequestParam(defaultValue = "20") int tamanho) {
        Filtro f = new Filtro(tipo, unidadeGestoraId, inicio, fim, naturezaId, fonteId, situacao);
        Page<MovimentoReceita> pag = movimentos.findAll(f.movimentos(tipoMovimento, "data"), paginar(pagina, tamanho, "data"));
        return new PaginaMovimentosDto(pag.getContent().stream()
                .map(m -> new LinhaMovimentoDto(MovimentoDto.de(m), ArrecadacaoDto.de(m.getArrecadacao()))).toList(),
                pag.getTotalElements(), pag.getNumber(), pag.getSize());
    }

    private static PageRequest paginar(int pagina, int tamanho, String data) {
        return PageRequest.of(Math.max(pagina, 0), Math.clamp(tamanho, 1, 100),
                Sort.by(Sort.Order.desc(data), Sort.Order.desc("id")));
    }

    /** O mesmo filtro serve às receitas, pela data do crédito, e aos movimentos, pela data deles. */
    private record Filtro(TipoLancamento tipo, Long unidadeGestoraId, LocalDate inicio, LocalDate fim, Long naturezaId,
                          Long fonteId, SituacaoArrecadacao situacao) {

        Predicate condicao(CriteriaBuilder cb, Path<?> receita, Path<LocalDate> data) {
            List<Predicate> p = new ArrayList<>();
            // excluídas nunca aparecem na pesquisa, só no histórico de exclusões
            p.add(cb.notEqual(receita.get("situacao"), SituacaoArrecadacao.EXCLUIDA));
            if (tipo != null) p.add(cb.equal(receita.get("tipo"), tipo));
            if (unidadeGestoraId != null) p.add(cb.equal(receita.get("unidadeGestora").get("id"), unidadeGestoraId));
            if (inicio != null) p.add(cb.greaterThanOrEqualTo(data, inicio));
            if (fim != null) p.add(cb.lessThanOrEqualTo(data, fim));
            if (naturezaId != null) p.add(cb.equal(receita.get("natureza").get("id"), naturezaId));
            if (fonteId != null) p.add(cb.equal(receita.get("fonte").get("id"), fonteId));
            if (situacao != null) p.add(cb.equal(receita.get("situacao"), situacao));
            return cb.and(p.toArray(Predicate[]::new));
        }

        /** @param data "data" para a lista, "dataEfeito" para os totais */
        Specification<MovimentoReceita> movimentos(MovimentoReceita.Tipo tipoMovimento, String data) {
            return (raiz, consulta, cb) -> {
                Predicate p = condicao(cb, raiz.get("arrecadacao"), raiz.get(data));
                return tipoMovimento == null ? p : cb.and(p, cb.equal(raiz.get("tipo"), tipoMovimento));
            };
        }
    }
}
