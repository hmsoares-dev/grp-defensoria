package br.gov.sp.defensoria.grp.imoveis.api;

import br.gov.sp.defensoria.grp.comum.Versao;
import br.gov.sp.defensoria.grp.imoveis.aplicacao.ApoioImoveisService;
import br.gov.sp.defensoria.grp.imoveis.aplicacao.ApoioImoveisService.DadosItem;
import br.gov.sp.defensoria.grp.imoveis.dominio.ItemApoioImovel;
import br.gov.sp.defensoria.grp.imoveis.dominio.Ocupacao;
import br.gov.sp.defensoria.grp.imoveis.dominio.TipoApoio;
import br.gov.sp.defensoria.grp.imoveis.dominio.TipoResposta;
import java.util.Arrays;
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

/** Tabelas de apoio do módulo de Imóveis: quem usa o módulo consulta; incluir, alterar e excluir é do módulo Tabelas. */
@RestController
@RequestMapping("/api/v1/apoio-imoveis")
class ApoioImoveisController {

    record ItemDto(Long id, TipoApoio tipo, String codigo, String descricao, TipoResposta tipoResposta,
                   String unidadeMedida, Ocupacao natureza, boolean ativo, Versao versao) {
        static ItemDto de(ItemApoioImovel i) {
            return new ItemDto(i.getId(), i.getTipo(), i.getCodigo(), i.getDescricao(), i.getTipoResposta(),
                    i.getUnidadeMedida(), i.getNatureza(), i.isAtivo(), Versao.de(i));
        }
    }

    record TipoDto(TipoApoio tipo, String titulo) {
    }

    private final ApoioImoveisService apoio;

    ApoioImoveisController(ApoioImoveisService apoio) {
        this.apoio = apoio;
    }

    @GetMapping
    List<TipoDto> tipos() {
        return Arrays.stream(TipoApoio.values()).map(t -> new TipoDto(t, t.titulo())).toList();
    }

    @GetMapping("/{tipo}")
    @Transactional(readOnly = true)
    List<ItemDto> listar(@PathVariable TipoApoio tipo) {
        return apoio.listar(tipo).stream().map(ItemDto::de).toList();
    }

    @PostMapping("/{tipo}")
    @ResponseStatus(HttpStatus.CREATED)
    ItemDto incluir(@PathVariable TipoApoio tipo, @RequestBody DadosItem d) {
        return ItemDto.de(apoio.salvar(null, tipo, d));
    }

    @PutMapping("/{tipo}/{id:\\d+}")
    ItemDto alterar(@PathVariable TipoApoio tipo, @PathVariable Long id, @RequestBody DadosItem d) {
        return ItemDto.de(apoio.salvar(id, tipo, d));
    }

    @DeleteMapping("/{tipo}/{id:\\d+}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluir(@PathVariable TipoApoio tipo, @PathVariable Long id) {
        apoio.excluir(id);
    }
}
