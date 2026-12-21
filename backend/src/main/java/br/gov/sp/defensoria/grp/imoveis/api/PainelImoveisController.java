package br.gov.sp.defensoria.grp.imoveis.api;

import br.gov.sp.defensoria.grp.imoveis.aplicacao.CustoImovelService;
import br.gov.sp.defensoria.grp.imoveis.aplicacao.CustoImovelService.Alerta;
import br.gov.sp.defensoria.grp.imoveis.aplicacao.CustoImovelService.Custo;
import br.gov.sp.defensoria.grp.imoveis.aplicacao.CustoImovelService.LinhaPainel;
import br.gov.sp.defensoria.grp.imoveis.aplicacao.ImoveisService;
import br.gov.sp.defensoria.grp.imoveis.dominio.Imovel;
import java.time.LocalDate;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Quanto custa cada Unidade (histórico) e o painel de todas, com os avisos. */
@RestController
@RequestMapping("/api/v1/imoveis")
@Transactional(readOnly = true)
class PainelImoveisController {

    record CustoDto(Custo custo, List<Alerta> avisos) {
    }

    record PainelDto(int ano, List<LinhaPainel> unidades, List<Alerta> avisos) {
    }

    private final CustoImovelService custos;
    private final ImoveisService imoveis;

    PainelImoveisController(CustoImovelService custos, ImoveisService imoveis) {
        this.custos = custos;
        this.imoveis = imoveis;
    }

    @GetMapping("/{id:\\d+}/custo")
    CustoDto custo(@PathVariable Long id) {
        Imovel i = imoveis.imovel(id);
        return new CustoDto(custos.custo(i), custos.alertasDo(i));
    }

    @GetMapping("/painel")
    PainelDto painel(@RequestParam(required = false) Integer ano, @RequestParam(required = false) Long regionalId,
                     @RequestParam(defaultValue = "false") boolean inativos) {
        int a = ano == null ? LocalDate.now().getYear() : ano;
        return new PainelDto(a, custos.painel(a, regionalId, inativos), custos.alertas(regionalId));
    }
}
