package br.gov.sp.defensoria.grp.comum.regras;

import br.gov.sp.defensoria.grp.comum.acesso.AcessoUsuario;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Listas do sistema (Tabelas). Todos consultam, para escolher nas telas; só Administrador muda. */
@RestController
@RequestMapping("/api/v1/listas-sistema")
class ListaSistemaController {

    private final ListasDoSistema servico;
    private final ItemListaRepository itens;

    ListaSistemaController(ListasDoSistema servico, ItemListaRepository itens) {
        this.servico = servico;
        this.itens = itens;
    }

    record PeriodoDto(Long id, String descricao, LocalDate inicio, LocalDate fim, String motivo, String motivoFim,
                      String registradoPor) {
        static PeriodoDto de(ItemLista i) {
            return new PeriodoDto(i.getId(), i.getDescricao(), i.getInicio(), i.getFim(), i.getMotivo(),
                    i.getMotivoFim(), i.getCriadoPor());
        }
    }

    /** periodos: do mais novo para o mais antigo. */
    record ItemDto(String codigo, List<PeriodoDto> periodos) {
    }

    record ListaDto(ListaSistema codigo, String modulo, String nome, String descricao, boolean numerica,
                    List<ItemDto> itens) {
    }

    record ListasDto(boolean podeAlterar, List<ListaDto> listas) {
    }

    record ItemRequest(
            String codigo,
            @NotBlank(message = "Informe o nome") @Size(max = 300, message = "Máximo de 300 caracteres") String descricao,
            @NotNull(message = "Informe a data") LocalDate inicio,
            @NotBlank(message = "Informe o motivo") @Size(max = 500, message = "Máximo de 500 caracteres") String motivo) {
    }

    record FimRequest(
            @NotNull(message = "Informe a data") LocalDate aPartirDe,
            @NotBlank(message = "Informe o motivo") @Size(max = 500, message = "Máximo de 500 caracteres") String motivo) {
    }

    @GetMapping
    ListasDto listar(HttpServletRequest requisicao) {
        Map<ListaSistema, List<ItemLista>> porLista = itens.findAllByOrderByInicioDesc().stream()
                .collect(Collectors.groupingBy(ItemLista::getLista));
        return new ListasDto(
                requisicao.getAttribute(AcessoUsuario.class.getName()) instanceof AcessoUsuario a && a.administrador(),
                Arrays.stream(ListaSistema.values()).map(l -> new ListaDto(l, l.modulo(), l.nome(), l.descricao(),
                        l.numerica(), porLista.getOrDefault(l, List.of()).stream().sorted(ListasDoSistema.ordem(l))
                                .collect(Collectors.groupingBy(ItemLista::getCodigo, LinkedHashMap::new,
                                        Collectors.mapping(PeriodoDto::de, Collectors.toList())))
                                .entrySet().stream().map(e -> new ItemDto(e.getKey(), e.getValue())).toList())).toList());
    }

    @PostMapping("/{lista}/itens")
    @ResponseStatus(HttpStatus.CREATED)
    PeriodoDto incluir(@PathVariable ListaSistema lista, @Valid @RequestBody ItemRequest r) {
        return PeriodoDto.de(servico.incluir(lista, r.codigo(), r.descricao(), r.inicio(), r.motivo()));
    }

    @PostMapping("/{lista}/itens/{codigo}/periodos")
    @ResponseStatus(HttpStatus.CREATED)
    PeriodoDto mudar(@PathVariable ListaSistema lista, @PathVariable String codigo, @Valid @RequestBody ItemRequest r) {
        return PeriodoDto.de(servico.mudar(lista, codigo, r.descricao(), r.inicio(), r.motivo()));
    }

    @PostMapping("/{lista}/itens/{codigo}/fim")
    PeriodoDto encerrar(@PathVariable ListaSistema lista, @PathVariable String codigo, @Valid @RequestBody FimRequest r) {
        return PeriodoDto.de(servico.encerrar(lista, codigo, r.aPartirDe(), r.motivo()));
    }

    @DeleteMapping("/{lista}/itens/{codigo}/marcada")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancelar(@PathVariable ListaSistema lista, @PathVariable String codigo) {
        servico.cancelar(lista, codigo);
    }
}
