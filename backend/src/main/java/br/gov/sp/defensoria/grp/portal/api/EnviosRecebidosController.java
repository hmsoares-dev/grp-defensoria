package br.gov.sp.defensoria.grp.portal.api;

import br.gov.sp.defensoria.grp.comum.api.ArquivoGuardado;
import br.gov.sp.defensoria.grp.portal.aplicacao.AcessosService;
import br.gov.sp.defensoria.grp.portal.aplicacao.AcessosService.AcessoConvidado;
import br.gov.sp.defensoria.grp.portal.aplicacao.AcessosService.AcessoDto;
import br.gov.sp.defensoria.grp.portal.aplicacao.EnviosService;
import br.gov.sp.defensoria.grp.portal.aplicacao.EnviosService.EnvioRecebidoDto;
import br.gov.sp.defensoria.grp.portal.dominio.ArquivoEnvio;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.data.domain.AuditorAware;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Lado da Defensoria: notas e documentos recebidos pelo portal e acesso dos fornecedores. */
@RestController
@RequestMapping("/api/v1")
class EnviosRecebidosController {

    private final EnviosService envios;
    private final AcessosService acessos;
    private final AuditorAware<String> auditor;

    EnviosRecebidosController(EnviosService envios, AcessosService acessos, AuditorAware<String> auditor) {
        this.envios = envios;
        this.acessos = acessos;
        this.auditor = auditor;
    }

    record DevolucaoRequest(@NotBlank(message = "Informe o motivo")
                            @Size(max = 1000, message = "No máximo 1000 caracteres") String motivo) {
    }

    record AcessoRequest(@NotNull(message = "Escolha o fornecedor") Long fornecedorId,
                         @NotBlank(message = "Informe o nome") @Size(max = 150, message = "No máximo 150 caracteres") String nome,
                         @NotBlank(message = "Informe o e-mail") @Email(message = "E-mail inválido")
                         @Size(max = 90, message = "No máximo 90 caracteres") String email) {
    }

    record AtivoRequest(@NotNull Boolean ativo) {
    }

    @GetMapping("/envios-fornecedores")
    List<EnvioRecebidoDto> recebidos() {
        return envios.recebidos();
    }

    @GetMapping("/envios-fornecedores/{id}")
    EnvioRecebidoDto recebido(@PathVariable Long id) {
        return envios.recebido(id);
    }

    @PostMapping("/envios-fornecedores/{id}/conferencia")
    EnvioRecebidoDto conferir(@PathVariable Long id) {
        return envios.conferir(id, usuario());
    }

    @PostMapping("/envios-fornecedores/{id}/devolucao")
    EnvioRecebidoDto devolver(@PathVariable Long id, @Valid @RequestBody DevolucaoRequest r) {
        return envios.devolver(id, r.motivo(), usuario());
    }

    @GetMapping("/envios-fornecedores/arquivos/{id}")
    ResponseEntity<byte[]> arquivo(@PathVariable Long id) {
        ArquivoEnvio a = envios.arquivo(id);
        return ArquivoGuardado.abrir(a.getNomeArquivo(), tipo(a), a.getConteudo());
    }

    /** O XML veio de fora: vai como arquivo comum, só para baixar. */
    static String tipo(ArquivoEnvio a) {
        return a.getTipo() == ArquivoEnvio.Tipo.PDF ? MediaType.APPLICATION_PDF_VALUE : MediaType.APPLICATION_OCTET_STREAM_VALUE;
    }

    @GetMapping("/acessos-fornecedores")
    List<AcessoDto> acessos() {
        return acessos.listar();
    }

    @PostMapping("/acessos-fornecedores")
    @ResponseStatus(HttpStatus.CREATED)
    AcessoConvidado incluir(@Valid @RequestBody AcessoRequest r) {
        return acessos.incluir(r.fornecedorId(), r.nome(), r.email());
    }

    @PostMapping("/acessos-fornecedores/{id}/convite")
    AcessoConvidado convidar(@PathVariable Long id) {
        return acessos.convidar(id);
    }

    @PutMapping("/acessos-fornecedores/{id}/ativo")
    AcessoDto definirAtivo(@PathVariable Long id, @Valid @RequestBody AtivoRequest r) {
        return acessos.definirAtivo(id, r.ativo());
    }

    private String usuario() {
        return auditor.getCurrentAuditor().orElseThrow();
    }
}
