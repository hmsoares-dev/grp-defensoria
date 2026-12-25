package br.gov.sp.defensoria.grp.contratos.fiscalizacao;

import br.gov.sp.defensoria.grp.contratos.dominio.TipoDocumentoPagamento;
import br.gov.sp.defensoria.grp.contratos.fiscalizacao.FiscalizacaoController.AtesteDto;
import br.gov.sp.defensoria.grp.contratos.fiscalizacao.FiscalizacaoService.DadosAteste;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Ateste da despesa sem contrato. Fica nas rotas da despesa, para valer o acesso desse módulo. */
@RestController
@RequestMapping("/api/v1/despesas-sem-contrato/{despesaId}/atestes")
class AtesteDespesaController {

    private final FiscalizacaoService servico;

    AtesteDespesaController(FiscalizacaoService servico) {
        this.servico = servico;
    }

    record AtesteDespesaRequest(
            @NotNull(message = "Informe o mês de referência") LocalDate competencia,
            @NotNull(message = "Informe o tipo de documento") TipoDocumentoPagamento tipoDocumento,
            @NotBlank(message = "Informe o número do documento") @Size(max = 30, message = "No máximo 30 caracteres") String numeroDocumento,
            LocalDate dataEmissao,
            @NotNull(message = "Informe o valor do documento") @DecimalMin(value = "0.01", message = "Valor inválido")
            @Digits(integer = 13, fraction = 2, message = "Valor com no máximo 2 casas decimais") BigDecimal valorDocumento,
            @DecimalMin(value = "0", message = "A glosa não pode ser negativa")
            @Digits(integer = 13, fraction = 2, message = "Valor com no máximo 2 casas decimais") BigDecimal glosaAdicional,
            @Size(max = 1000, message = "No máximo 1000 caracteres") String motivoGlosaAdicional,
            @Size(max = 200, message = "No máximo 200 caracteres") String atestante,
            LocalDate dataAteste,
            @Size(max = 2000, message = "No máximo 2000 caracteres") String observacao) {

        DadosAteste dados() {
            return new DadosAteste(competencia, tipoDocumento, numeroDocumento, dataEmissao, valorDocumento,
                    glosaAdicional, motivoGlosaAdicional, null, null, atestante, dataAteste, observacao, List.of(), List.of());
        }
    }

    @GetMapping
    @Transactional(readOnly = true)
    List<AtesteDto> atestes(@PathVariable Long despesaId) {
        return servico.atestesDaDespesa(despesaId).stream().map(AtesteDto::de).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    AtesteDto incluir(@PathVariable Long despesaId, @Valid @RequestBody AtesteDespesaRequest r) {
        return AtesteDto.de(servico.incluirAtesteDespesa(despesaId, r.dados()));
    }

    @PutMapping("/{id}")
    @Transactional
    AtesteDto alterar(@PathVariable Long despesaId, @PathVariable Long id, @Valid @RequestBody AtesteDespesaRequest r) {
        return AtesteDto.de(servico.alterarAtesteDespesa(despesaId, id, r.dados()));
    }

    @PostMapping("/{id}/atestado")
    @Transactional
    AtesteDto atestar(@PathVariable Long despesaId, @PathVariable Long id) {
        return AtesteDto.de(servico.atestarDespesa(despesaId, id));
    }

    @PostMapping("/{id}/reabertura")
    @Transactional
    AtesteDto reabrir(@PathVariable Long despesaId, @PathVariable Long id) {
        return AtesteDto.de(servico.reabrirAtesteDespesa(despesaId, id));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void excluir(@PathVariable Long despesaId, @PathVariable Long id) {
        servico.excluirAtesteDespesa(despesaId, id);
    }
}
