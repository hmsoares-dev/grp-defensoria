package br.gov.sp.defensoria.grp.tabelas.api;

import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.Versao;
import br.gov.sp.defensoria.grp.tabelas.dominio.ItemTabela;
import br.gov.sp.defensoria.grp.tabelas.dominio.TipoTabela;
import br.gov.sp.defensoria.grp.tabelas.infra.ItemTabelaRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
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

/** Tabelas simples do módulo Tabelas (módulos, status, tipos de conta, setores de parceria...). */
@RestController
@RequestMapping("/api/v1/tabelas/itens")
class ItemTabelaController {

    private final ItemTabelaRepository repositorio;

    ItemTabelaController(ItemTabelaRepository repositorio) {
        this.repositorio = repositorio;
    }

    record ItemDto(Long id, TipoTabela tipo, String codigo, String descricao, Long moduloId, boolean ativo, Versao versao) {
        static ItemDto de(ItemTabela i) {
            return new ItemDto(i.getId(), i.getTipo(), i.getCodigo(), i.getDescricao(), i.getModuloId(), i.isAtivo(), Versao.de(i));
        }
    }

    record NovoItemRequest(
            @NotNull(message = "Informe a tabela") TipoTabela tipo,
            @Size(max = 30, message = "Código: no máximo 30 caracteres") String codigo,
            @NotBlank(message = "Informe a descrição") @Size(max = 300, message = "No máximo 300 caracteres")
            String descricao,
            Long moduloId) {
    }

    record AlterarItemRequest(
            @Size(max = 30, message = "Código: no máximo 30 caracteres") String codigo,
            @NotBlank(message = "Informe a descrição") @Size(max = 300, message = "No máximo 300 caracteres")
            String descricao,
            Long moduloId,
            Boolean ativo) {
    }

    @GetMapping
    @Transactional(readOnly = true)
    List<ItemDto> listar(@RequestParam TipoTabela tipo) {
        return repositorio.findAllByTipoOrderByDescricaoAsc(tipo).stream().map(ItemDto::de).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    ItemDto incluir(@Valid @RequestBody NovoItemRequest r) {
        ItemTabela item = new ItemTabela(r.tipo());
        preencher(item, r.codigo(), r.descricao(), r.moduloId(), true);
        return ItemDto.de(repositorio.save(item));
    }

    @PutMapping("/{id}")
    @Transactional
    ItemDto alterar(@PathVariable Long id, @Valid @RequestBody AlterarItemRequest r) {
        ItemTabela item = repositorio.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Item não encontrado."));
        preencher(item, r.codigo(), r.descricao(), r.moduloId(), r.ativo() == null || r.ativo());
        return ItemDto.de(item);
    }

    private void preencher(ItemTabela item, String codigo, String descricao, Long moduloId, boolean ativo) {
        TipoTabela tipo = item.getTipo();
        Long modulo = null;
        if (tipo == TipoTabela.STATUS) {
            if (moduloId == null) {
                throw new RegraNegocioException("Informe o módulo do status.");
            }
            modulo = repositorio.findById(moduloId)
                    .orElseThrow(() -> new RegraNegocioException("Módulo não encontrado."))
                    .exigirTipo(TipoTabela.MODULO).getId();
        }
        String desc = descricao.trim();
        Long moduloFinal = modulo;
        boolean repetido = repositorio.findAllByTipoOrderByDescricaoAsc(tipo).stream()
                .anyMatch(o -> !Objects.equals(o.getId(), item.getId())
                        && Objects.equals(o.getModuloId(), moduloFinal)
                        && o.getDescricao().equalsIgnoreCase(desc));
        if (repetido) {
            throw new RegraNegocioException("Já existe " + tipo.nome() + " com a descrição \"" + desc + "\".");
        }
        String cod = codigo == null || codigo.isBlank() ? null : codigo.trim().toUpperCase(Locale.ROOT);
        item.alterar(cod, desc, modulo, ativo);
    }
}
