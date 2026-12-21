package br.gov.sp.defensoria.grp.licitacoes.api;

import br.gov.sp.defensoria.grp.licitacoes.aplicacao.PncpService;
import br.gov.sp.defensoria.grp.licitacoes.dominio.EnvioPncp;
import br.gov.sp.defensoria.grp.licitacoes.dominio.UnidadePncp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Integração com o PNCP: situação da configuração, unidades, tabelas de domínio, PCA e histórico de envios. */
@RestController
@RequestMapping("/api/v1/licitacoes")
@Transactional
class PncpController {

    record EnvioDto(Long id, String operacao, Long pcaId, Long processoId, String ambiente, String metodo,
                    String endereco, String conteudo, Integer statusHttp, String resposta, boolean sucesso,
                    String enviadoPor, Instant enviadoEm) {
        static EnvioDto de(EnvioPncp e) {
            return new EnvioDto(e.getId(), e.getOperacao(), e.getPcaId(), e.getProcessoId(), e.getAmbiente(), e.getMetodo(),
                    e.getEndereco(), e.getConteudo(), e.getStatusHttp(), e.getResposta(), e.isSucesso(), e.getCriadoPor(),
                    e.getCriadoEm());
        }
    }

    record UnidadeDto(Long unidadeGestoraId, String cnpjOrgao, String codigoUnidade) {
        static UnidadeDto de(UnidadePncp u) {
            return new UnidadeDto(u.getUnidadeGestoraId(), u.getCnpjOrgao(), u.getCodigoUnidade());
        }
    }

    record SituacaoDto(PncpService.Status status, List<UnidadeDto> unidades) {
    }

    record UnidadeRequest(String cnpjOrgao, String codigoUnidade) {
    }

    private final PncpService servico;

    PncpController(PncpService servico) {
        this.servico = servico;
    }

    @GetMapping("/pncp")
    @Transactional(readOnly = true)
    SituacaoDto situacao() {
        return new SituacaoDto(servico.status(), servico.unidades().stream().map(UnidadeDto::de).toList());
    }

    @PutMapping("/pncp/unidades/{ugId}")
    UnidadeDto salvarUnidade(@PathVariable Long ugId, @RequestBody UnidadeRequest r) {
        return UnidadeDto.de(servico.salvarUnidade(ugId, r.cnpjOrgao(), r.codigoUnidade()));
    }

    @PostMapping("/pncp/dominios")
    Map<String, Integer> atualizarDominios() {
        return servico.atualizarDominios();
    }

    @GetMapping("/pncp/envios")
    @Transactional(readOnly = true)
    List<EnvioDto> envios() {
        return servico.envios(null, null).stream().map(EnvioDto::de).toList();
    }

    @GetMapping("/pcas/{id}/pncp")
    @Transactional(readOnly = true)
    List<PncpService.Operacao> previaPca(@PathVariable Long id) {
        return servico.previaPca(id);
    }

    @PostMapping("/pcas/{id}/pncp")
    PncpService.Resultado enviarPca(@PathVariable Long id) {
        return servico.enviarPca(id);
    }

    @GetMapping("/pcas/{id}/pncp/envios")
    @Transactional(readOnly = true)
    List<EnvioDto> enviosPca(@PathVariable Long id) {
        return servico.envios(id, null).stream().map(EnvioDto::de).toList();
    }
}
