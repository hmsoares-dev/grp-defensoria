package br.gov.sp.defensoria.grp.frota.api;

import br.gov.sp.defensoria.grp.comum.Versao;
import br.gov.sp.defensoria.grp.frota.aplicacao.AtestadoService;
import br.gov.sp.defensoria.grp.frota.aplicacao.CadastrosFrotaService;
import br.gov.sp.defensoria.grp.frota.aplicacao.ManutencaoService;
import br.gov.sp.defensoria.grp.frota.aplicacao.PainelFrotaService;
import br.gov.sp.defensoria.grp.frota.aplicacao.PainelFrotaService.Painel;
import br.gov.sp.defensoria.grp.frota.dominio.Manutencao;
import br.gov.sp.defensoria.grp.frota.dominio.Veiculo;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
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

/** Revisões e reparos dos veículos próprios e painel de acompanhamento da frota. */
@RestController
@RequestMapping("/api/v1/frota")
@Transactional
class ManutencaoPainelController {

    private final ManutencaoService manutencoes;
    private final CadastrosFrotaService cadastros;
    private final PainelFrotaService painel;

    ManutencaoPainelController(ManutencaoService manutencoes, CadastrosFrotaService cadastros, PainelFrotaService painel) {
        this.manutencoes = manutencoes;
        this.cadastros = cadastros;
        this.painel = painel;
    }

    record ManutencaoDto(Long id, Long veiculoId, String veiculo, String unidade, Manutencao.Tipo tipo,
                         Manutencao.Situacao situacao, LocalDate dataEntrada, LocalDate dataSaida, Integer km,
                         String oficina, String descricao, String documento, BigDecimal valor,
                         LocalDate proximaRevisaoData, Integer proximaRevisaoKm, String criadoPor, Instant criadoEm, Versao versao) {
    }

    private ManutencaoDto dto(Manutencao m, Map<Long, Veiculo> veiculos) {
        Veiculo v = veiculos.get(m.getVeiculoId());
        String unidade = v == null ? null : cadastros.unidade(v.getUnidadeId()).getNome();
        return new ManutencaoDto(m.getId(), m.getVeiculoId(), v == null ? null : v.descricao(), unidade, m.getTipo(),
                m.getSituacao(), m.getDataEntrada(), m.getDataSaida(), m.getKm(), m.getOficina(), m.getDescricao(),
                m.getDocumento(), m.getValor(), m.getProximaRevisaoData(), m.getProximaRevisaoKm(), m.getCriadoPor(),
                m.getCriadoEm(), Versao.de(m));
    }

    private Map<Long, Veiculo> veiculos() {
        return cadastros.veiculos().stream().collect(Collectors.toMap(Veiculo::getId, Function.identity()));
    }

    @GetMapping("/manutencoes")
    @Transactional(readOnly = true)
    List<ManutencaoDto> listar(@RequestParam(required = false) Long veiculoId) {
        Map<Long, Veiculo> v = veiculos();
        return manutencoes.listar(veiculoId).stream().map(m -> dto(m, v)).toList();
    }

    @PostMapping("/manutencoes")
    @ResponseStatus(HttpStatus.CREATED)
    ManutencaoDto incluir(@RequestBody ManutencaoService.Dados d) {
        return dto(manutencoes.salvar(null, d), veiculos());
    }

    @PutMapping("/manutencoes/{id:\\d+}")
    ManutencaoDto alterar(@PathVariable Long id, @RequestBody ManutencaoService.Dados d) {
        return dto(manutencoes.salvar(id, d), veiculos());
    }

    @DeleteMapping("/manutencoes/{id:\\d+}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluir(@PathVariable Long id) {
        manutencoes.excluir(id);
    }

    @GetMapping("/painel")
    @Transactional(readOnly = true)
    Painel painel(@RequestParam(required = false) Integer ano, @RequestParam(required = false) Integer mes) {
        LocalDate hoje = LocalDate.now(AtestadoService.FUSO);
        return painel.painel(ano == null ? hoje.getYear() : ano, mes == null ? hoje.getMonthValue() : mes);
    }
}
