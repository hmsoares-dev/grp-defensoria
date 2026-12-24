package br.gov.sp.defensoria.grp.contratos.api;

import br.gov.sp.defensoria.grp.comum.Versao;
import br.gov.sp.defensoria.grp.contratos.aplicacao.ContratosService;
import br.gov.sp.defensoria.grp.contratos.dominio.ItemApoio;
import br.gov.sp.defensoria.grp.contratos.dominio.TipoItemApoio;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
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

/** Tabelas de apoio do contrato (classificação, modalidade, centros de custo, tipos de anexo...). */
@RestController
@RequestMapping("/api/v1/apoio-contratos")
class ApoioContratosController {

    private final ContratosService servico;

    ApoioContratosController(ContratosService servico) {
        this.servico = servico;
    }

    record ItemApoioDto(Long id, TipoItemApoio tipo, String descricao, boolean ativo, Versao versao) {
        static ItemApoioDto de(ItemApoio i) {
            return new ItemApoioDto(i.getId(), i.getTipo(), i.getDescricao(), i.isAtivo(), Versao.de(i));
        }
    }

    record NovoItemRequest(
            @NotNull(message = "Informe o tipo") TipoItemApoio tipo,
            @NotBlank(message = "Informe a descrição") @Size(max = 300, message = "No máximo 300 caracteres")
            String descricao) {
    }

    record AlterarItemRequest(
            @NotBlank(message = "Informe a descrição") @Size(max = 300, message = "No máximo 300 caracteres")
            String descricao,
            Boolean ativo) {
    }

    @GetMapping
    @Transactional(readOnly = true)
    List<ItemApoioDto> listar(@RequestParam TipoItemApoio tipo) {
        return servico.itensApoio(tipo).stream().map(ItemApoioDto::de).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    ItemApoioDto incluir(@Valid @RequestBody NovoItemRequest r) {
        return ItemApoioDto.de(servico.incluirItemApoio(r.tipo(), r.descricao()));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void excluir(@PathVariable Long id) {
        servico.excluirItemApoio(id);
    }

    @PutMapping("/{id}")
    @Transactional
    ItemApoioDto alterar(@PathVariable Long id, @Valid @RequestBody AlterarItemRequest r) {
        return ItemApoioDto.de(servico.alterarItemApoio(id, r.descricao(), r.ativo() == null || r.ativo()));
    }
}
