package br.gov.sp.defensoria.grp.portal.api;

import br.gov.sp.defensoria.grp.portal.aplicacao.DocumentosContratoService;
import br.gov.sp.defensoria.grp.portal.aplicacao.DocumentosContratoService.ContratoDocumentosDto;
import br.gov.sp.defensoria.grp.portal.aplicacao.EnviosService.Opcao;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.time.YearMonth;
import java.util.List;
import java.util.Set;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Lado da Defensoria: os tipos de documento que cada contrato pede ao fornecedor. */
@RestController
@RequestMapping("/api/v1/documentos-contratos")
class DocumentosContratosController {

    private final DocumentosContratoService documentos;

    DocumentosContratosController(DocumentosContratoService documentos) {
        this.documentos = documentos;
    }

    record InclusaoRequest(@NotNull(message = "Escolha o contrato") Long contratoId,
                           @NotEmpty(message = "Escolha ao menos um tipo de documento") Set<@NotNull String> tipos,
                           @NotNull(message = "Informe o mês de início") YearMonth inicio) {
    }

    record FimRequest(@NotNull(message = "Informe o mês") YearMonth aPartirDe) {
    }

    @GetMapping
    List<ContratoDocumentosDto> listar() {
        return documentos.listar();
    }

    @GetMapping("/tipos")
    List<Opcao> tipos() {
        return documentos.tipos();
    }

    @PostMapping
    ContratoDocumentosDto incluir(@Valid @RequestBody InclusaoRequest r) {
        return documentos.incluir(r.contratoId(), r.tipos(), r.inicio());
    }

    @PutMapping("/{id}/fim")
    ContratoDocumentosDto encerrar(@PathVariable Long id, @Valid @RequestBody FimRequest r) {
        return documentos.encerrar(id, r.aPartirDe());
    }
}
