package br.gov.sp.defensoria.grp.licitacoes.api;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.Versao;
import br.gov.sp.defensoria.grp.licitacoes.aplicacao.PncpService;
import br.gov.sp.defensoria.grp.licitacoes.dominio.EnvioPncp;
import br.gov.sp.defensoria.grp.licitacoes.dominio.SituacaoEnvio;
import br.gov.sp.defensoria.grp.licitacoes.dominio.UnidadePncp;
import br.gov.sp.defensoria.grp.licitacoes.aplicacao.DominioPncpService;
import br.gov.sp.defensoria.grp.licitacoes.aplicacao.DominioPncpService.Codigo;
import br.gov.sp.defensoria.grp.licitacoes.aplicacao.DominioPncpService.Tabela;
import br.gov.sp.defensoria.grp.licitacoes.dominio.SecaoDocumento;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.springframework.transaction.annotation.Propagation;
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
                    String enviadoPor, Instant enviadoEm, SituacaoEnvio situacao, boolean aConferir,
                    boolean primeiraPublicacao) {
        static EnvioDto de(EnvioPncp e) {
            return new EnvioDto(e.getId(), e.getOperacao(), e.getPcaId(), e.getProcessoId(), e.getAmbiente(), e.getMetodo(),
                    e.getEndereco(), e.getConteudo(), e.getStatusHttp(), e.getResposta(), e.isSucesso(), e.getCriadoPor(),
                    e.getCriadoEm(), e.getSituacao(), e.aConferir(), e.primeiraPublicacao());
        }
    }

    record ConferenciaRequest(Boolean recebido, Integer ano, Integer numero) {
        boolean exigirRecebido() {
            if (recebido == null) {
                throw new RegraNegocioException("Informe se o PNCP recebeu ou não.");
            }
            return recebido;
        }
    }

    /** Número da publicação no portal; vazio, o GRP passa a tratar como não publicado. */
    record CorrecaoRequest(Integer ano, Integer numero) {
    }

    record UnidadeDto(Long unidadeGestoraId, String cnpjOrgao, String codigoUnidade, Versao versao) {
        static UnidadeDto de(UnidadePncp u) {
            return new UnidadeDto(u.getUnidadeGestoraId(), u.getCnpjOrgao(), u.getCodigoUnidade(), Versao.de(u));
        }
    }

    record SituacaoDto(PncpService.Status status, List<UnidadeDto> unidades) {
    }

    record UnidadeRequest(String cnpjOrgao, String codigoUnidade) {
    }

    record SecaoDto(String chave, String tipo, String inciso, String titulo, boolean obrigatoria, String ajuda) {
    }

    record DominiosDto(Map<Tabela, List<Codigo>> tabelas, List<SecaoDto> secoes) {
    }

    private final PncpService servico;

    private final DominioPncpService dominios;

    PncpController(PncpService servico, DominioPncpService dominios) {
        this.servico = servico;
        this.dominios = dominios;
    }

    @GetMapping("/dominios")
    @Transactional(readOnly = true)
    DominiosDto dominios() {
        return new DominiosDto(dominios.todas(), Arrays.stream(SecaoDocumento.values())
                .map(s -> new SecaoDto(s.name(), s.tipo().name(), s.inciso(), s.titulo(), s.obrigatoria(), s.ajuda())).toList());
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
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    Map<String, Integer> atualizarDominios() {
        return servico.atualizarDominios();
    }

    @GetMapping("/pncp/envios")
    @Transactional(readOnly = true)
    List<EnvioDto> envios() {
        return servico.envios(null, null).stream().map(EnvioDto::de).toList();
    }
}
