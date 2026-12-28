package br.gov.sp.defensoria.grp.frota.api;

import br.gov.sp.defensoria.grp.comum.Versao;
import br.gov.sp.defensoria.grp.frota.aplicacao.CadastrosFrotaService;
import br.gov.sp.defensoria.grp.frota.aplicacao.CadastrosFrotaService.DadosEmpresa;
import br.gov.sp.defensoria.grp.frota.aplicacao.CadastrosFrotaService.DadosUnidade;
import br.gov.sp.defensoria.grp.frota.aplicacao.CadastrosFrotaService.DadosVeiculo;
import br.gov.sp.defensoria.grp.frota.dominio.Empresa;
import br.gov.sp.defensoria.grp.frota.dominio.Servico;
import br.gov.sp.defensoria.grp.frota.dominio.Unidade;
import br.gov.sp.defensoria.grp.frota.dominio.Veiculo;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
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

/** Cadastros da frota (Gestor/Administrador alteram; todos consultam). */
@RestController
@RequestMapping("/api/v1/frota")
@Transactional
class CadastrosFrotaController {

    private final CadastrosFrotaService cadastros;

    CadastrosFrotaController(CadastrosFrotaService cadastros) {
        this.cadastros = cadastros;
    }

    record UnidadeDto(Long id, Long unidadeDefensoriaId, String nome, String sigla, String regional, String endereco, boolean ativa,
                      boolean usaVeiculoProprio, boolean usaLocacao, boolean usaAplicativo, boolean usaCombustivel,
                      long veiculos, Versao versao) {
        static UnidadeDto de(Unidade u, long veiculos) {
            return new UnidadeDto(u.getId(), u.getUnidadeDefensoriaId(), u.getNome(), u.getSigla(), u.getRegional(), u.getEndereco(), u.isAtiva(),
                    u.isUsaVeiculoProprio(), u.isUsaLocacao(), u.isUsaAplicativo(), u.isUsaCombustivel(), veiculos, Versao.de(u));
        }
    }

    record EmpresaDto(Long id, Servico servico, String servicoDescricao, String nome, String cnpj,
                      String numeroContrato, LocalDate vigenciaFim, boolean ativa, Versao versao) {
        static EmpresaDto de(Empresa e) {
            return new EmpresaDto(e.getId(), e.getServico(), e.getServico().descricao(), e.getNome(), e.getCnpj(),
                    e.getNumeroContrato(), e.getVigenciaFim(), e.isAtiva(), Versao.de(e));
        }
    }

    record VeiculoDto(Long id, Veiculo.Propriedade propriedade, String placa, String prefixo, String marcaModelo,
                      Short anoFabricacao, Short anoModelo, String cor, Veiculo.Combustivel combustivel,
                      String renavam, Long unidadeId, String unidade, Long locadoraId, String locadora,
                      BigDecimal valorMensal, boolean comMotorista, String cartaoCombustivel, Integer kmAtual,
                      boolean ativo, String observacao, Versao versao) {
    }

    private VeiculoDto dto(Veiculo v, Map<Long, Unidade> unidades, Map<Long, Empresa> empresas) {
        Unidade u = unidades.get(v.getUnidadeId());
        Empresa e = v.getLocadoraId() == null ? null : empresas.get(v.getLocadoraId());
        return new VeiculoDto(v.getId(), v.getPropriedade(), v.getPlaca(), v.getPrefixo(), v.getMarcaModelo(),
                v.getAnoFabricacao(), v.getAnoModelo(), v.getCor(), v.getCombustivel(), v.getRenavam(),
                v.getUnidadeId(), u == null ? null : u.getNome(), v.getLocadoraId(), e == null ? null : e.getNome(),
                v.getValorMensal(), v.isComMotorista(), v.getCartaoCombustivel(), v.getKmAtual(), v.isAtivo(),
                v.getObservacao(), Versao.de(v));
    }

    private Map<Long, Unidade> unidades() {
        return cadastros.unidades().stream().collect(Collectors.toMap(Unidade::getId, Function.identity()));
    }

    private Map<Long, Empresa> empresas() {
        return cadastros.empresas().stream().collect(Collectors.toMap(Empresa::getId, Function.identity()));
    }

    @GetMapping("/unidades")
    @Transactional(readOnly = true)
    List<UnidadeDto> unidadesLista() {
        Map<Long, Long> porUnidade = cadastros.veiculos().stream().filter(Veiculo::isAtivo)
                .collect(Collectors.groupingBy(Veiculo::getUnidadeId, Collectors.counting()));
        return cadastros.unidades().stream().map(u -> UnidadeDto.de(u, porUnidade.getOrDefault(u.getId(), 0L))).toList();
    }

    @PostMapping("/unidades")
    @ResponseStatus(HttpStatus.CREATED)
    UnidadeDto incluirUnidade(@RequestBody DadosUnidade d) {
        return UnidadeDto.de(cadastros.salvarUnidade(null, d), 0);
    }

    @PutMapping("/unidades/{id:\\d+}")
    UnidadeDto alterarUnidade(@PathVariable Long id, @RequestBody DadosUnidade d) {
        return UnidadeDto.de(cadastros.salvarUnidade(id, d), 0);
    }

    @GetMapping("/empresas")
    @Transactional(readOnly = true)
    List<EmpresaDto> empresasLista(@RequestParam(required = false) Servico servico) {
        return cadastros.empresas().stream().filter(e -> servico == null || e.getServico() == servico)
                .map(EmpresaDto::de).toList();
    }

    @PostMapping("/empresas")
    @ResponseStatus(HttpStatus.CREATED)
    EmpresaDto incluirEmpresa(@RequestBody DadosEmpresa d) {
        return EmpresaDto.de(cadastros.salvarEmpresa(null, d));
    }

    @PutMapping("/empresas/{id:\\d+}")
    EmpresaDto alterarEmpresa(@PathVariable Long id, @RequestBody DadosEmpresa d) {
        return EmpresaDto.de(cadastros.salvarEmpresa(id, d));
    }

    @GetMapping("/veiculos")
    @Transactional(readOnly = true)
    List<VeiculoDto> veiculosLista(@RequestParam(required = false) Long unidadeId,
                                   @RequestParam(required = false) Veiculo.Propriedade propriedade) {
        Map<Long, Unidade> u = unidades();
        Map<Long, Empresa> e = empresas();
        return cadastros.veiculos().stream()
                .filter(v -> unidadeId == null || v.getUnidadeId().equals(unidadeId))
                .filter(v -> propriedade == null || v.getPropriedade() == propriedade)
                .map(v -> dto(v, u, e)).toList();
    }

    @PostMapping("/veiculos")
    @ResponseStatus(HttpStatus.CREATED)
    VeiculoDto incluirVeiculo(@RequestBody DadosVeiculo d) {
        return dto(cadastros.salvarVeiculo(null, d), unidades(), empresas());
    }

    @PutMapping("/veiculos/{id:\\d+}")
    VeiculoDto alterarVeiculo(@PathVariable Long id, @RequestBody DadosVeiculo d) {
        return dto(cadastros.salvarVeiculo(id, d), unidades(), empresas());
    }
}
