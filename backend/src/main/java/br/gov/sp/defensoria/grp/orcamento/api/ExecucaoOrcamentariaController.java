package br.gov.sp.defensoria.grp.orcamento.api;

import br.gov.sp.defensoria.grp.comum.Versao;
import br.gov.sp.defensoria.grp.orcamento.ExecucaoDaDespesa.EmpenhoDaDotacao;
import br.gov.sp.defensoria.grp.orcamento.aplicacao.AlteracaoOrcamentariaService;
import br.gov.sp.defensoria.grp.orcamento.aplicacao.AlteracaoOrcamentariaService.NovoItem;
import br.gov.sp.defensoria.grp.orcamento.aplicacao.SaldoDotacoesService;
import br.gov.sp.defensoria.grp.orcamento.aplicacao.SaldoDotacoesService.SaldoDotacao;
import br.gov.sp.defensoria.grp.orcamento.aplicacao.SaldoDotacoesService.Valores;
import br.gov.sp.defensoria.grp.orcamento.dominio.AlteracaoOrcamentaria;
import br.gov.sp.defensoria.grp.orcamento.dominio.ClassificacaoDespesa;
import br.gov.sp.defensoria.grp.orcamento.dominio.DotacaoInicial;
import br.gov.sp.defensoria.grp.orcamento.dominio.ItemAlteracao;
import br.gov.sp.defensoria.grp.orcamento.dominio.OperacaoAlteracao;
import br.gov.sp.defensoria.grp.orcamento.dominio.RecursoAlteracao;
import br.gov.sp.defensoria.grp.orcamento.dominio.SituacaoAlteracao;
import br.gov.sp.defensoria.grp.orcamento.dominio.TipoAlteracao;
import br.gov.sp.defensoria.grp.receita.ReceitaParaOrcamento;
import br.gov.sp.defensoria.grp.receita.ReceitaParaOrcamento.Fonte;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Execução orçamentária: saldo das dotações, créditos adicionais e remanejamentos. */
@RestController
@RequestMapping("/api/v1")
class ExecucaoOrcamentariaController {

    private final SaldoDotacoesService saldos;
    private final AlteracaoOrcamentariaService alteracoes;
    private final ReceitaParaOrcamento receita;

    ExecucaoOrcamentariaController(SaldoDotacoesService saldos, AlteracaoOrcamentariaService alteracoes,
                                   ReceitaParaOrcamento receita) {
        this.saldos = saldos;
        this.alteracoes = alteracoes;
        this.receita = receita;
    }

    record Ref(Long id, String codigo, String descricao) {
        static Ref de(ClassificacaoDespesa c) {
            return new Ref(c.getId(), c.getCodigo(), c.getDescricao());
        }
    }

    /** Dotação resumida (UG, programa de trabalho, natureza e fonte). */
    record DotacaoResumo(Long id, Ref unidadeGestora, String programaTrabalho, Ref funcao, Ref subfuncao, Ref programa,
                         Ref acao, Ref natureza, Ref fonte, Integer criadaPorAlteracao) {
    }

    private static Ref fonte(Long id, Fonte f) {
        return f == null ? new Ref(id, "?", "") : new Ref(f.id(), f.codigo(), f.descricao());
    }

    private static DotacaoResumo resumo(DotacaoInicial d, Fonte f) {
        var u = d.getUnidadeGestora();
        return new DotacaoResumo(d.getId(), new Ref(u.getId(), u.getCodigo(), u.getNome()), d.getProgramaTrabalho(),
                Ref.de(d.getFuncao()), Ref.de(d.getSubfuncao()), Ref.de(d.getPrograma()), Ref.de(d.getAcao()),
                Ref.de(d.getNatureza()), fonte(d.getFonteId(), f),
                d.getAlteracao() == null ? null : d.getAlteracao().getNumero());
    }

    // ---------- Saldo das dotações ----------

    record SaldoDto(DotacaoResumo dotacao, Valores valores) {
        static SaldoDto de(SaldoDotacao s) {
            return new SaldoDto(resumo(s.dotacao(), s.fonte()), s.valores());
        }
    }

    record SaldosDto(List<SaldoDto> itens, Valores totais) {
    }

    @GetMapping("/loas/{exercicio}/saldos")
    @Transactional(readOnly = true)
    SaldosDto saldos(@PathVariable int exercicio, @RequestParam(required = false) Long unidadeGestoraId,
                     @RequestParam(required = false) Long naturezaId, @RequestParam(required = false) Long fonteId) {
        List<SaldoDto> itens = saldos.saldos(exercicio, unidadeGestoraId, naturezaId, fonteId).stream()
                .map(SaldoDto::de).toList();
        return new SaldosDto(itens, somar(itens.stream().map(SaldoDto::valores).toList()));
    }

    private static Valores somar(List<Valores> lista) {
        BigDecimal[] t = new BigDecimal[8];
        java.util.Arrays.fill(t, BigDecimal.ZERO);
        for (Valores v : lista) {
            t[0] = t[0].add(v.inicial());
            t[1] = t[1].add(v.suplementado());
            t[2] = t[2].add(v.reduzido());
            t[3] = t[3].add(v.atualizada());
            t[4] = t[4].add(v.empenhado());
            t[5] = t[5].add(v.liquidado());
            t[6] = t[6].add(v.pago());
            t[7] = t[7].add(v.disponivel());
        }
        return new Valores(t[0], t[1], t[2], t[3], t[4], t[5], t[6], t[7]);
    }

    record MovimentoDto(Long alteracaoId, int numero, TipoAlteracao tipo, String ato, LocalDate dataAto,
                        OperacaoAlteracao operacao, BigDecimal valor, Instant efetivadaEm) {
    }

    record DetalheDto(SaldoDto saldo, List<MovimentoDto> movimentos, List<EmpenhoDaDotacao> empenhos) {
    }

    @GetMapping("/dotacoes/{id}/saldo")
    @Transactional(readOnly = true)
    DetalheDto detalhe(@PathVariable Long id) {
        var d = saldos.detalhe(id);
        List<MovimentoDto> movimentos = d.movimentos().stream().map(i -> {
            var a = i.getAlteracao();
            return new MovimentoDto(a.getId(), a.getNumero(), a.getTipo(), ato(a), a.getDataAto(), i.getOperacao(),
                    i.getValor(), a.getEfetivadaEm());
        }).toList();
        return new DetalheDto(SaldoDto.de(d.saldo()), movimentos, d.empenhos());
    }

    private static String ato(AlteracaoOrcamentaria a) {
        if (a.getNumeroAto() == null) {
            return null;
        }
        return (a.getTipoAto() == null ? "" : a.getTipoAto() + " nº ") + a.getNumeroAto();
    }

    // ---------- Alterações orçamentárias ----------

    record AlteracaoRequest(
            @NotNull(message = "Informe o tipo") TipoAlteracao tipo,
            RecursoAlteracao recurso,
            @Size(max = 30, message = "No máximo 30 caracteres") String tipoAto,
            @Size(max = 30, message = "No máximo 30 caracteres") String numeroAto,
            LocalDate dataAto,
            LocalDate dataPublicacao,
            @Size(max = 2000, message = "No máximo 2000 caracteres") String justificativa) {
        AlteracaoOrcamentaria.Dados dados() {
            return new AlteracaoOrcamentaria.Dados(tipo, recurso, tipoAto, numeroAto, dataAto, dataPublicacao, justificativa);
        }
    }

    record ItemDto(Long id, OperacaoAlteracao operacao, boolean dotacaoNova, DotacaoResumo dotacao, BigDecimal valor,
                   Valores saldoAtual) {
    }

    record AlteracaoDto(Long id, int exercicio, int numero, TipoAlteracao tipo, RecursoAlteracao recurso,
                        String tipoAto, String numeroAto, LocalDate dataAto, LocalDate dataPublicacao,
                        String justificativa, String justificativaFontes, SituacaoAlteracao situacao,
                        Instant efetivadaEm, String efetivadaPor,
                        BigDecimal totalAcrescimos, BigDecimal totalReducoes, List<ItemDto> itens,
                        Instant criadoEm, String criadoPor, Versao versao) {
    }

    private AlteracaoDto dto(AlteracaoOrcamentaria a, boolean comItens) {
        List<ItemDto> itens = List.of();
        if (comItens) {
            Set<Long> idsFontes = a.getItens().stream().map(ItemAlteracao::getFonteId).collect(Collectors.toSet());
            Map<Long, Fonte> fontes = receita.fontes(idsFontes).stream()
                    .collect(Collectors.toMap(Fonte::id, Function.identity()));
            Map<Long, Valores> valores = a.getSituacao() == SituacaoAlteracao.RASCUNHO
                    ? alteracoes.valoresDosItens(a) : Map.of();
            itens = a.getItens().stream().map(i -> new ItemDto(i.getId(), i.getOperacao(), i.isDotacaoNova(),
                    resumoItem(i, fontes.get(i.getFonteId())), i.getValor(),
                    i.getDotacao() == null ? null : valores.get(i.getDotacao().getId()))).toList();
        }
        return new AlteracaoDto(a.getId(), a.getLoa().getExercicio(), a.getNumero(), a.getTipo(), a.getRecurso(),
                a.getTipoAto(), a.getNumeroAto(), a.getDataAto(), a.getDataPublicacao(), a.getJustificativa(),
                a.getJustificativaFontes(), a.getSituacao(), a.getEfetivadaEm(), a.getEfetivadaPor(),
                a.total(OperacaoAlteracao.ACRESCIMO), a.total(OperacaoAlteracao.REDUCAO), itens, a.getCriadoEm(), a.getCriadoPor(), Versao.de(a));
    }

    private static DotacaoResumo resumoItem(ItemAlteracao i, Fonte f) {
        if (i.getDotacao() != null) {
            return resumo(i.getDotacao(), f);
        }
        var u = i.getUnidadeGestora();
        return new DotacaoResumo(null, new Ref(u.getId(), u.getCodigo(), u.getNome()), i.getProgramaTrabalho(),
                Ref.de(i.getFuncao()), Ref.de(i.getSubfuncao()), Ref.de(i.getPrograma()), Ref.de(i.getAcao()),
                Ref.de(i.getNatureza()), fonte(i.getFonteId(), f), null);
    }

    @GetMapping("/loas/{exercicio}/alteracoes")
    @Transactional(readOnly = true)
    List<AlteracaoDto> listar(@PathVariable int exercicio) {
        return alteracoes.listar(exercicio).stream().map(a -> dto(a, false)).toList();
    }

    @PostMapping("/loas/{exercicio}/alteracoes")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    AlteracaoDto criar(@PathVariable int exercicio, @Valid @RequestBody AlteracaoRequest r) {
        return dto(alteracoes.criar(exercicio, r.dados()), true);
    }

    @GetMapping("/alteracoes-orcamentarias/{id}")
    @Transactional(readOnly = true)
    AlteracaoDto obter(@PathVariable Long id) {
        return dto(alteracoes.obter(id), true);
    }

    @PutMapping("/alteracoes-orcamentarias/{id}")
    @Transactional
    AlteracaoDto alterar(@PathVariable Long id, @Valid @RequestBody AlteracaoRequest r) {
        return dto(alteracoes.alterar(id, r.dados()), true);
    }

    @DeleteMapping("/alteracoes-orcamentarias/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void excluir(@PathVariable Long id) {
        alteracoes.excluir(id);
    }

    @PostMapping("/alteracoes-orcamentarias/{id}/efetivacao")
    @Transactional
    AlteracaoDto efetivar(@PathVariable Long id, @RequestBody(required = false) EfetivacaoRequest r) {
        return dto(alteracoes.efetivar(id, r == null ? null : r.justificativaFontes()), true);
    }

    /** Só o Administrador Geral, com justificativa. */
    @PostMapping("/alteracoes-orcamentarias/{id}/reabertura")
    @Transactional
    AlteracaoDto reabrir(@PathVariable Long id) {
        return dto(alteracoes.reabrir(id), true);
    }

    /** Justificativa pedida só quando a alteração troca a fonte de recurso. */
    record EfetivacaoRequest(String justificativaFontes) {
    }

    record ItemRequest(
            @NotNull(message = "Informe se é acréscimo ou redução") OperacaoAlteracao operacao,
            Long dotacaoId,
            Long unidadeGestoraId, Long funcaoId, Long subfuncaoId, Long programaId, Long acaoId, Long naturezaId,
            Long fonteId,
            @NotNull(message = "Informe o valor")
            @DecimalMin(value = "0.01", message = "O valor deve ser maior que zero")
            @Digits(integer = 13, fraction = 2, message = "Valor com no máximo 2 casas decimais") BigDecimal valor) {
    }

    record ValorRequest(
            @NotNull(message = "Informe o valor")
            @DecimalMin(value = "0.01", message = "O valor deve ser maior que zero")
            @Digits(integer = 13, fraction = 2, message = "Valor com no máximo 2 casas decimais") BigDecimal valor) {
    }

    @PostMapping("/alteracoes-orcamentarias/{id}/itens")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    AlteracaoDto incluirItem(@PathVariable Long id, @Valid @RequestBody ItemRequest r) {
        alteracoes.incluirItem(id, new NovoItem(r.operacao(), r.dotacaoId(), r.unidadeGestoraId(), r.funcaoId(),
                r.subfuncaoId(), r.programaId(), r.acaoId(), r.naturezaId(), r.fonteId(), r.valor()));
        return dto(alteracoes.obter(id), true);
    }

    @PutMapping("/alteracoes-orcamentarias/{id}/itens/{itemId}")
    @Transactional
    AlteracaoDto alterarItem(@PathVariable Long id, @PathVariable Long itemId, @Valid @RequestBody ValorRequest r) {
        alteracoes.alterarValorItem(id, itemId, r.valor());
        return dto(alteracoes.obter(id), true);
    }

    @DeleteMapping("/alteracoes-orcamentarias/{id}/itens/{itemId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void excluirItem(@PathVariable Long id, @PathVariable Long itemId) {
        alteracoes.excluirItem(id, itemId);
    }
}
