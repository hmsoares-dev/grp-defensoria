package br.gov.sp.defensoria.grp.comum.copia;

import br.gov.sp.defensoria.grp.comum.acesso.AcessoUsuario;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Cópia de segurança (Tabelas), só do Administrador. O arquivo nunca sai por aqui: ele tem todos os dados do GRP. */
@RestController
@RequestMapping("/api/v1/copias-seguranca")
class CopiaSegurancaController {

    private final CopiasDeSeguranca copias;

    CopiaSegurancaController(CopiasDeSeguranca copias) {
        this.copias = copias;
    }

    /** @param disponivel se o arquivo continua na pasta */
    record CopiaDto(Long id, Instant iniciadaEm, Instant terminadaEm, boolean automatica, String solicitadaPor, String arquivo,
                    Long tamanho, String erro, String segundoArquivo, String erroSegunda, Instant apagadaEm, boolean disponivel) {
    }

    /** @param ativa falso quando a cópia não é feita pelo GRP neste servidor */
    record SituacaoDto(boolean ativa, boolean automatica, int horario, String pasta, String segundaPasta,
                       List<String> avisos, List<CopiaDto> copias) {
    }

    record AvisosDto(List<String> avisos) {
    }

    private CopiaDto dto(CopiaSeguranca c) {
        return new CopiaDto(c.id(), c.iniciadaEm(), c.terminadaEm(), c.automatica(), c.solicitadaPor(), c.arquivo(), c.tamanho(),
                c.erro(), c.segundoArquivo(), c.erroSegunda(), c.apagadaEm(), copias.intacta(c));
    }

    @GetMapping
    SituacaoDto situacao() {
        return new SituacaoDto(copias.ativa(), copias.automatica(), copias.horario(), copias.pasta().toString(),
                copias.segundaPasta().map(Object::toString).orElse(null), copias.avisos(),
                copias.ultimas().stream().map(this::dto).toList());
    }

    /** Leve, para o aviso que aparece em todas as telas. */
    @GetMapping("/avisos")
    AvisosDto avisos() {
        return new AvisosDto(copias.avisos());
    }

    @PostMapping
    CopiaDto fazerAgora(HttpServletRequest requisicao) {
        // no computador local não há login: quem pede vem das regras de acesso
        AcessoUsuario acesso = (AcessoUsuario) requisicao.getAttribute(AcessoUsuario.class.getName());
        return dto(copias.fazerAgora(acesso.login()));
    }
}
