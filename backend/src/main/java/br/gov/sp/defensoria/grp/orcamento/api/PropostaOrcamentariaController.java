package br.gov.sp.defensoria.grp.orcamento.api;

import br.gov.sp.defensoria.grp.orcamento.aplicacao.PropostaOrcamentariaService;
import br.gov.sp.defensoria.grp.orcamento.aplicacao.PropostaOrcamentariaService.Chave;
import br.gov.sp.defensoria.grp.orcamento.aplicacao.PropostaOrcamentariaService.Comparacao;
import br.gov.sp.defensoria.grp.orcamento.aplicacao.PropostaOrcamentariaService.Etapa;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** POS e PLOA de cada dotação e a comparação com a LOA aprovada. */
@RestController
@RequestMapping("/api/v1/propostas-orcamentarias")
class PropostaOrcamentariaController {

    private final PropostaOrcamentariaService servico;

    PropostaOrcamentariaController(PropostaOrcamentariaService servico) {
        this.servico = servico;
    }

    record ValoresRequest(
            @NotNull(message = "Informe a Unidade Gestora") Long unidadeGestoraId,
            @NotNull(message = "Informe a função") Long funcaoId,
            @NotNull(message = "Informe a subfunção") Long subfuncaoId,
            @NotNull(message = "Informe o programa") Long programaId,
            @NotNull(message = "Informe a ação") Long acaoId,
            @NotNull(message = "Informe a natureza da despesa") Long naturezaId,
            @NotNull(message = "Informe a fonte de recurso") Long fonteId,
            @DecimalMin(value = "0", message = "O valor não pode ser negativo")
            @Digits(integer = 13, fraction = 2, message = "Valor com no máximo 2 casas decimais") BigDecimal pos,
            @DecimalMin(value = "0", message = "O valor não pode ser negativo")
            @Digits(integer = 13, fraction = 2, message = "Valor com no máximo 2 casas decimais") BigDecimal ploa) {
    }

    record ValorEtapaRequest(
            @NotNull(message = "Informe a Unidade Gestora") Long unidadeGestoraId,
            @NotNull(message = "Informe a função") Long funcaoId,
            @NotNull(message = "Informe a subfunção") Long subfuncaoId,
            @NotNull(message = "Informe o programa") Long programaId,
            @NotNull(message = "Informe a ação") Long acaoId,
            @NotNull(message = "Informe a natureza da despesa") Long naturezaId,
            @NotNull(message = "Informe a fonte de recurso") Long fonteId,
            @DecimalMin(value = "0", message = "O valor não pode ser negativo")
            @Digits(integer = 13, fraction = 2, message = "Valor com no máximo 2 casas decimais") BigDecimal valor) {
    }

    @GetMapping("/{exercicio}")
    @Transactional(readOnly = true)
    Comparacao comparacao(@PathVariable int exercicio) {
        return servico.comparacao(exercicio);
    }

    /** Inclui, altera ou (com os dois valores vazios) apaga a POS/PLOA de uma dotação. */
    @PutMapping("/{exercicio}")
    @Transactional
    ResponseEntity<Void> salvar(@PathVariable int exercicio, @Valid @RequestBody ValoresRequest r) {
        servico.salvar(exercicio, new Chave(r.unidadeGestoraId(), r.funcaoId(), r.subfuncaoId(), r.programaId(),
                r.acaoId(), r.naturezaId(), r.fonteId()), r.pos(), r.ploa());
        return ResponseEntity.noContent().build();
    }

    /** Telas POS e PLOA: grava só o valor de uma etapa (pos ou ploa), mantendo o da outra; vazio apaga. */
    @PutMapping("/{exercicio}/{etapa}")
    @Transactional
    ResponseEntity<Void> salvarEtapa(@PathVariable int exercicio, @PathVariable String etapa,
                                     @Valid @RequestBody ValorEtapaRequest r) {
        Etapa e = switch (etapa) {
            case "pos" -> Etapa.POS;
            case "ploa" -> Etapa.PLOA;
            default -> throw new br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException("Etapa inválida: use pos ou ploa.");
        };
        servico.salvarEtapa(exercicio, new Chave(r.unidadeGestoraId(), r.funcaoId(), r.subfuncaoId(), r.programaId(),
                r.acaoId(), r.naturezaId(), r.fonteId()), e, r.valor());
        return ResponseEntity.noContent().build();
    }
}
