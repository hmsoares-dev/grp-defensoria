package br.gov.sp.defensoria.grp.equipamentos.api;

import br.gov.sp.defensoria.grp.comum.Versao;
import br.gov.sp.defensoria.grp.comum.regras.ListaSistema;
import br.gov.sp.defensoria.grp.comum.regras.ListasDoSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegrasDoSistema;
import br.gov.sp.defensoria.grp.equipamentos.aplicacao.LicencasService;
import br.gov.sp.defensoria.grp.equipamentos.dominio.DistribuicaoLicenca;
import br.gov.sp.defensoria.grp.equipamentos.dominio.Licenca;
import br.gov.sp.defensoria.grp.equipamentos.infra.LicencaRepository;
import br.gov.sp.defensoria.grp.unidades.UnidadesDaDefensoria;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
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

/** Licenças de software distribuídas. */
@RestController
@RequestMapping("/api/v1/equipamentos/licencas")
@Transactional
class LicencasController {

    enum Validade { VENCIDA, VENCENDO, EM_DIA }

    /** @param com nomes de quem está com a licença, para a pesquisa
     *  @param validade nula na licença sem prazo */
    record LicencaDto(Long id, String produto, String fabricante, String tipo, String tipoNome, int quantidade, int distribuidas,
                      int saldo, LocalDate inicio, LocalDate fim, Validade validade, String contrato, String sei, String observacao,
                      List<String> com) {
    }

    record DistribuicaoDto(Long id, String responsavel, String matricula, String cargo, Long unidadeId, String unidadeNome,
                           LocalDate dataEntrega, int quantidade, String conta, String sei, String observacao, LocalDate dataRetirada,
                           String motivoRetirada, String registradoPor, Versao versao) {
    }

    /** @param distribuicoes primeiro as que estão com alguém, e em cada grupo a mais nova antes */
    record LicencaDetalheDto(LicencaDto licenca, List<DistribuicaoDto> distribuicoes, Versao versao) {
    }

    private final LicencasService servico;
    private final LicencaRepository licencas;
    private final UnidadesDaDefensoria unidades;
    private final ListasDoSistema listas;
    private final RegrasDoSistema regras;

    LicencasController(LicencasService servico, LicencaRepository licencas, UnidadesDaDefensoria unidades, ListasDoSistema listas,
                       RegrasDoSistema regras) {
        this.servico = servico;
        this.licencas = licencas;
        this.unidades = unidades;
        this.listas = listas;
        this.regras = regras;
    }

    /** Nomes e a regra de aviso, lidos uma vez por resposta. */
    private final class Montagem {
        private final Map<Long, String> nomesUnidades = unidades.nomes();
        private final Map<String, String> tipos = listas.nomes(ListaSistema.LICENCA_TIPO);
        private final LocalDate hoje = LocalDate.now();
        private final LocalDate avisa = hoje.plusDays(regras.inteiro(RegraSistema.LICENCA_AVISO_VENCIMENTO, hoje));

        private LicencaDto licenca(Licenca l) {
            LocalDate fim = l.getFim();
            Validade validade = fim == null ? null : fim.isBefore(hoje) ? Validade.VENCIDA : fim.isAfter(avisa) ? Validade.EM_DIA : Validade.VENCENDO;
            return new LicencaDto(l.getId(), l.getProduto(), l.getFabricante(), l.getTipo(), tipos.getOrDefault(l.getTipo(), l.getTipo()),
                    l.getQuantidade(), l.distribuidas(), l.saldo(), l.getInicio(), fim, validade, l.getContrato(), l.getSei(), l.getObservacao(),
                    l.getDistribuicoes().stream().filter(d -> d.getDataRetirada() == null)
                            .flatMap(d -> Stream.of(d.getResponsavel(), nomesUnidades.get(d.getUnidadeId()), d.getConta()))
                            .filter(Objects::nonNull).distinct().toList());
        }

        private DistribuicaoDto distribuicao(DistribuicaoLicenca d) {
            return new DistribuicaoDto(d.getId(), d.getResponsavel(), d.getMatricula(), d.getCargo(), d.getUnidadeId(),
                    nomesUnidades.get(d.getUnidadeId()), d.getDataEntrega(), d.getQuantidade(), d.getConta(), d.getSei(), d.getObservacao(),
                    d.getDataRetirada(), d.getMotivoRetirada(), d.getCriadoPor(), Versao.de(d));
        }
    }

    private LicencaDetalheDto detalhe(Licenca l) {
        Montagem m = new Montagem();
        return new LicencaDetalheDto(m.licenca(l), l.getDistribuicoes().stream()
                .sorted(Comparator.comparing((DistribuicaoLicenca d) -> d.getDataRetirada() != null)
                        .thenComparing(DistribuicaoLicenca::getDataEntrega, Comparator.reverseOrder())
                        .thenComparing(DistribuicaoLicenca::getId, Comparator.reverseOrder()))
                .map(m::distribuicao).toList(), Versao.de(l));
    }

    @GetMapping
    @Transactional(readOnly = true)
    List<LicencaDto> listar() {
        Montagem m = new Montagem();
        return licencas.todas().stream().sorted(Comparator.comparing(Licenca::getProduto, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(Licenca::getId)).map(m::licenca).toList();
    }

    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    LicencaDetalheDto obter(@PathVariable Long id) {
        return detalhe(servico.licenca(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    LicencaDetalheDto incluir(@RequestBody Licenca.Dados d) {
        return detalhe(servico.incluir(d));
    }

    @PutMapping("/{id}")
    LicencaDetalheDto alterar(@PathVariable Long id, @RequestBody Licenca.Dados d) {
        return detalhe(servico.alterar(id, d));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluir(@PathVariable Long id) {
        servico.excluir(id);
    }

    @PostMapping("/{id}/distribuicoes")
    @ResponseStatus(HttpStatus.CREATED)
    LicencaDetalheDto distribuir(@PathVariable Long id, @RequestBody DistribuicaoLicenca.Dados d) {
        return detalhe(servico.distribuir(id, d));
    }

    @PutMapping("/distribuicoes/{id}")
    LicencaDetalheDto alterarDistribuicao(@PathVariable Long id, @RequestBody DistribuicaoLicenca.Dados d) {
        return detalhe(servico.alterarDistribuicao(id, d));
    }

    @DeleteMapping("/distribuicoes/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluirDistribuicao(@PathVariable Long id) {
        servico.excluirDistribuicao(id);
    }

    @PutMapping("/distribuicoes/{id}/retirada")
    LicencaDetalheDto retirar(@PathVariable Long id, @RequestBody DistribuicaoLicenca.Retirada r) {
        return detalhe(servico.retirar(id, r));
    }

    @DeleteMapping("/distribuicoes/{id}/retirada")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancelarRetirada(@PathVariable Long id) {
        servico.cancelarRetirada(id);
    }
}
