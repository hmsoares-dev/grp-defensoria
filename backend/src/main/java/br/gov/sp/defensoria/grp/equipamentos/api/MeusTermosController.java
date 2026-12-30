package br.gov.sp.defensoria.grp.equipamentos.api;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.acesso.ServicoAcesso;
import br.gov.sp.defensoria.grp.equipamentos.aplicacao.AparelhosService;
import br.gov.sp.defensoria.grp.equipamentos.dominio.EnvioTermo;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Termos que a pessoa recebeu para assinar. Não exige perfil: cada um só vê e assina o que foi enviado para o próprio
 * usuário de rede.
 */
@RestController
@RequestMapping("/api/v1/meus-termos")
@Transactional
class MeusTermosController {

    /** @param assinatura o que vai no fim do termo; nulo enquanto não foi assinado
     *  @param motivo da recusa */
    record MeuTermoDto(Long id, EnvioTermo.Termo termo, String equipamento, String nome, String login, String texto,
                       EnvioTermo.Situacao situacao, Instant enviadoEm, String enviadoPor, Instant respondidoEm, String motivo,
                       String assinatura) {
        static MeuTermoDto de(EnvioTermo x) {
            return new MeuTermoDto(x.getId(), x.getTermo(), x.getEntrega().getAparelho().nomeCompleto(), x.getNome(), x.getLogin(),
                    x.getTexto(), x.getSituacao(), x.getCriadoEm(), x.getCriadoPor(), x.getRespondidoEm(), x.getMotivo(),
                    x.getSituacao() == EnvioTermo.Situacao.ASSINADO ? x.textoDaAssinatura() : null);
        }
    }

    /** @param semLogin o GRP está sem usuário e senha: aparecem os termos de todos e a assinatura não comprova quem assinou */
    record MeusTermosDto(boolean semLogin, List<MeuTermoDto> termos) {
    }

    record AssinaturaRequest(boolean concordo) {
    }

    record RecusaRequest(String motivo) {
    }

    private final AparelhosService servico;
    private final ServicoAcesso acesso;

    MeusTermosController(AparelhosService servico, ServicoAcesso acesso) {
        this.servico = servico;
        this.acesso = acesso;
    }

    private EnvioTermo.Quem quem(Authentication autenticacao, HttpServletRequest requisicao) {
        String login = acesso.acessoDe(autenticacao, requisicao).login();
        boolean semLogin = acesso.simulacaoDisponivel() && ServicoAcesso.LOGIN_LOCAL.equals(login);
        return new EnvioTermo.Quem(login, requisicao.getRemoteAddr(), !semLogin);
    }

    @GetMapping
    @Transactional(readOnly = true)
    MeusTermosDto listar(Authentication autenticacao, HttpServletRequest requisicao) {
        EnvioTermo.Quem quem = quem(autenticacao, requisicao);
        return new MeusTermosDto(!quem.comLogin(), servico.meusTermos(quem).stream().map(MeuTermoDto::de).toList());
    }

    @PostMapping("/{id}/assinatura")
    MeuTermoDto assinar(@PathVariable Long id, @RequestBody AssinaturaRequest r, Authentication autenticacao, HttpServletRequest requisicao) {
        if (!r.concordo()) {
            throw new RegraNegocioException("Para assinar, marque que leu e concorda com o termo.");
        }
        return MeuTermoDto.de(servico.assinar(id, quem(autenticacao, requisicao)));
    }

    @PostMapping("/{id}/recusa")
    MeuTermoDto recusar(@PathVariable Long id, @RequestBody RecusaRequest r, Authentication autenticacao, HttpServletRequest requisicao) {
        return MeuTermoDto.de(servico.recusar(id, quem(autenticacao, requisicao), r.motivo()));
    }

    @GetMapping("/{id}/word")
    @Transactional(readOnly = true)
    ResponseEntity<byte[]> word(@PathVariable Long id, Authentication autenticacao, HttpServletRequest requisicao) {
        return AparelhosController.baixar(servico.meuWord(id, quem(autenticacao, requisicao)));
    }
}
