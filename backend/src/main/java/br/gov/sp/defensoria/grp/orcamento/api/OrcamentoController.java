package br.gov.sp.defensoria.grp.orcamento.api;

import br.gov.sp.defensoria.grp.comum.Versao;
import br.gov.sp.defensoria.grp.orcamento.aplicacao.OrcamentoService;
import br.gov.sp.defensoria.grp.orcamento.aplicacao.OrcamentoService.DadosLei;
import br.gov.sp.defensoria.grp.orcamento.aplicacao.OrcamentoService.DotacaoComFonte;
import br.gov.sp.defensoria.grp.orcamento.aplicacao.OrcamentoService.NovaDotacao;
import br.gov.sp.defensoria.grp.orcamento.aplicacao.OrcamentoService.Resumo;
import br.gov.sp.defensoria.grp.orcamento.dominio.ClassificacaoDespesa;
import br.gov.sp.defensoria.grp.orcamento.dominio.DotacaoInicial;
import br.gov.sp.defensoria.grp.orcamento.dominio.Loa;
import br.gov.sp.defensoria.grp.orcamento.dominio.SituacaoLoa;
import br.gov.sp.defensoria.grp.orcamento.dominio.TipoClassificacaoDespesa;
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
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Módulo de Orçamento: LOA (dados da lei, despesa fixada, resumo com a receita) e classificações da despesa. */
@RestController
@RequestMapping("/api/v1")
class OrcamentoController {

    private final OrcamentoService servico;

    OrcamentoController(OrcamentoService servico) {
        this.servico = servico;
    }

    // ---------- Classificações da despesa ----------

    record ClassificacaoDto(Long id, String tipo, String codigo, String descricao, boolean ativa) {
        static ClassificacaoDto de(ClassificacaoDespesa c) {
            return new ClassificacaoDto(c.getId(), c.getTipo().name(), c.getCodigo(), c.getDescricao(), c.isAtiva());
        }
    }

    record ClassificacaoRequest(
            @NotNull(message = "Informe o tipo") TipoClassificacaoDespesa tipo,
            @NotBlank(message = "Informe o código") @Size(max = 20, message = "No máximo 20 caracteres") String codigo,
            @NotBlank(message = "Informe a descrição") @Size(max = 300, message = "No máximo 300 caracteres")
            String descricao) {
    }

    @GetMapping("/classificacoes-despesa")
    @Transactional(readOnly = true)
    List<ClassificacaoDto> classificacoes(@RequestParam TipoClassificacaoDespesa tipo) {
        return servico.classificacoes(tipo).stream().map(ClassificacaoDto::de).toList();
    }

    @PostMapping("/classificacoes-despesa")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    ClassificacaoDto incluirClassificacao(@Valid @RequestBody ClassificacaoRequest r) {
        return ClassificacaoDto.de(servico.incluirClassificacao(r.tipo(), r.codigo(), r.descricao()));
    }

    // ---------- LOA ----------

    record LoaRequest(
            @NotNull(message = "Informe o exercício")
            @Min(value = 2000, message = "Exercício inválido") @Max(value = 2100, message = "Exercício inválido")
            Integer exercicio,
            @Size(max = 30, message = "No máximo 30 caracteres") String numeroLei,
            LocalDate dataLei,
            LocalDate dataPublicacao,
            @Size(max = 500, message = "No máximo 500 caracteres") String observacao) {
    }

    record DadosLeiRequest(
            @Size(max = 30, message = "No máximo 30 caracteres") String numeroLei,
            LocalDate dataLei,
            LocalDate dataPublicacao,
            @Size(max = 500, message = "No máximo 500 caracteres") String observacao) {
    }

    record LoaDto(Long id, int exercicio, String numeroLei, LocalDate dataLei, LocalDate dataPublicacao,
                  String observacao, SituacaoLoa situacao, Instant publicadaEm, String publicadaPor,
                  long quantidadeDotacoes, BigDecimal despesaFixada, Instant criadoEm, String criadoPor, Versao versao) {
    }

    private LoaDto dto(Loa l) {
        return new LoaDto(l.getId(), l.getExercicio(), l.getNumeroLei(), l.getDataLei(), l.getDataPublicacao(),
                l.getObservacao(), l.getSituacao(), l.getPublicadaEm(), l.getPublicadaPor(),
                servico.quantidadeDotacoes(l), servico.totalDespesa(l), l.getCriadoEm(), l.getCriadoPor(), Versao.de(l));
    }

    @GetMapping("/loas")
    @Transactional(readOnly = true)
    List<LoaDto> loas() {
        return servico.loas().stream().map(this::dto).toList();
    }

    @GetMapping("/loas/{exercicio}")
    @Transactional(readOnly = true)
    LoaDto loa(@PathVariable int exercicio) {
        return dto(servico.loa(exercicio));
    }

    @PostMapping("/loas")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    LoaDto criar(@Valid @RequestBody LoaRequest r) {
        return dto(servico.criarLoa(r.exercicio(),
                new DadosLei(r.numeroLei(), r.dataLei(), r.dataPublicacao(), r.observacao())));
    }

    @PutMapping("/loas/{exercicio}")
    @Transactional
    LoaDto alterar(@PathVariable int exercicio, @Valid @RequestBody DadosLeiRequest r) {
        return dto(servico.alterarLoa(exercicio,
                new DadosLei(r.numeroLei(), r.dataLei(), r.dataPublicacao(), r.observacao())));
    }

    @PostMapping("/loas/{exercicio}/publicacao")
    @Transactional
    LoaDto publicar(@PathVariable int exercicio) {
        return dto(servico.publicar(exercicio));
    }

    @GetMapping("/loas/{exercicio}/resumo")
    @Transactional(readOnly = true)
    Resumo resumo(@PathVariable int exercicio) {
        return servico.resumo(exercicio);
    }

    // ---------- Despesa fixada ----------

    record Ref(Long id, String codigo, String descricao) {
        static Ref de(ClassificacaoDespesa c) {
            return new Ref(c.getId(), c.getCodigo(), c.getDescricao());
        }
    }

    record DotacaoDto(Long id, Ref unidadeGestora, String programaTrabalho, Ref funcao, Ref subfuncao, Ref programa,
                      Ref acao, Ref natureza, Ref fonte, BigDecimal valor, Instant criadoEm, String criadoPor,
                      Instant alteradoEm, String alteradoPor, Versao versao) {
        static DotacaoDto de(DotacaoComFonte c) {
            DotacaoInicial d = c.dotacao();
            var u = d.getUnidadeGestora();
            var f = c.fonte();
            return new DotacaoDto(d.getId(), new Ref(u.getId(), u.getCodigo(), u.getNome()), d.getProgramaTrabalho(),
                    Ref.de(d.getFuncao()), Ref.de(d.getSubfuncao()), Ref.de(d.getPrograma()), Ref.de(d.getAcao()),
                    Ref.de(d.getNatureza()),
                    f == null ? new Ref(d.getFonteId(), "?", "") : new Ref(f.id(), f.codigo(), f.descricao()),
                    d.getValor(), d.getCriadoEm(), d.getCriadoPor(), d.getAlteradoEm(), d.getAlteradoPor(), Versao.de(d));
        }
    }

    record DotacoesDto(List<DotacaoDto> itens, BigDecimal total) {
    }

    record DotacaoRequest(
            @NotNull(message = "Informe a Unidade Gestora") Long unidadeGestoraId,
            @NotNull(message = "Informe a função") Long funcaoId,
            @NotNull(message = "Informe a subfunção") Long subfuncaoId,
            @NotNull(message = "Informe o programa") Long programaId,
            @NotNull(message = "Informe a ação") Long acaoId,
            @NotNull(message = "Informe a natureza da despesa") Long naturezaId,
            @NotNull(message = "Informe a fonte de recurso") Long fonteId,
            @NotNull(message = "Informe o valor")
            @DecimalMin(value = "0.01", message = "O valor deve ser maior que zero")
            @Digits(integer = 13, fraction = 2, message = "Valor com no máximo 2 casas decimais") BigDecimal valor) {
    }

    record ValorRequest(
            @NotNull(message = "Informe o valor")
            @DecimalMin(value = "0.01", message = "O valor deve ser maior que zero")
            @Digits(integer = 13, fraction = 2, message = "Valor com no máximo 2 casas decimais") BigDecimal valor) {
    }

    @GetMapping("/loas/{exercicio}/dotacoes")
    @Transactional(readOnly = true)
    DotacoesDto dotacoes(@PathVariable int exercicio, @RequestParam(required = false) Long unidadeGestoraId) {
        List<DotacaoDto> itens = servico.dotacoes(exercicio, unidadeGestoraId).stream().map(DotacaoDto::de).toList();
        return new DotacoesDto(itens, itens.stream().map(DotacaoDto::valor).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    @PostMapping("/loas/{exercicio}/dotacoes")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    DotacaoDto incluirDotacao(@PathVariable int exercicio, @Valid @RequestBody DotacaoRequest r) {
        return DotacaoDto.de(servico.incluirDotacao(exercicio, new NovaDotacao(r.unidadeGestoraId(), r.funcaoId(),
                r.subfuncaoId(), r.programaId(), r.acaoId(), r.naturezaId(), r.fonteId(), r.valor())));
    }

    @PutMapping("/dotacoes/{id}")
    @Transactional
    DotacaoDto alterarValor(@PathVariable Long id, @Valid @RequestBody ValorRequest r) {
        return DotacaoDto.de(servico.alterarValor(id, r.valor()));
    }

    @DeleteMapping("/dotacoes/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void excluir(@PathVariable Long id) {
        servico.excluirDotacao(id);
    }
}
