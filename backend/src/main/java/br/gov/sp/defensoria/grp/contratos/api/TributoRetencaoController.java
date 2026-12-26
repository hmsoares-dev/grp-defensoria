package br.gov.sp.defensoria.grp.contratos.api;

import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.acesso.AcessoUsuario;
import br.gov.sp.defensoria.grp.contratos.dominio.TributoRetencao;
import br.gov.sp.defensoria.grp.contratos.infra.TributoRetencaoRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Impostos retidos no pagamento (Tabelas). Todos consultam, para escolher no pagamento; só o Administrador muda. */
@RestController
@RequestMapping("/api/v1/tributos-retencao")
@Transactional
class TributoRetencaoController {

    private final TributoRetencaoRepository tributos;

    TributoRetencaoController(TributoRetencaoRepository tributos) {
        this.tributos = tributos;
    }

    record VigenciaDto(Long id, LocalDate inicio, LocalDate fim, String motivo, String registradoPor) {
    }

    /** vigencias: da mais nova para a mais antiga. */
    record TributoDto(Long id, String nome, String descricao, List<VigenciaDto> vigencias) {
        static TributoDto de(TributoRetencao t) {
            return new TributoDto(t.getId(), t.getNome(), t.getDescricao(), t.getVigencias().stream()
                    .map(a -> new VigenciaDto(a.getId(), a.getInicio(), a.getFim(), a.getMotivo(),
                            a.getCriadoPor())).toList());
        }
    }

    record TributosDto(boolean podeAlterar, List<TributoDto> tributos) {
    }

    record VigenciaRequest(
            @NotNull(message = "Informe a data") LocalDate inicio,
            @NotBlank(message = "Informe o motivo") @Size(max = 500, message = "No máximo 500 caracteres") String motivo) {
    }

    record TributoRequest(
            @NotBlank(message = "Informe o nome") @Size(max = 100, message = "No máximo 100 caracteres") String nome,
            @Size(max = 500, message = "No máximo 500 caracteres") String descricao,
            @NotNull(message = "Informe o início") @Valid VigenciaRequest vigencia) {
    }

    record FimRequest(@NotNull(message = "Informe a data") LocalDate aPartirDe) {
    }

    @GetMapping
    @Transactional(readOnly = true)
    TributosDto listar(HttpServletRequest requisicao) {
        return new TributosDto(
                requisicao.getAttribute(AcessoUsuario.class.getName()) instanceof AcessoUsuario a && a.administrador(),
                tributos.findAllByOrderByNomeAsc().stream().map(TributoDto::de).toList());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    TributoDto incluir(@Valid @RequestBody TributoRequest r) {
        if (tributos.existsByNomeIgnoreCaseAndIdNot(r.nome().trim(), -1L)) {
            throw new RegraNegocioException("Já existe um imposto com esse nome.");
        }
        return TributoDto.de(tributos.save(new TributoRetencao(r.nome(), r.descricao(), r.vigencia().inicio(),
                r.vigencia().motivo(), LocalDate.now())));
    }

    @PostMapping("/{id}/vigencias")
    @ResponseStatus(HttpStatus.CREATED)
    TributoDto retomar(@PathVariable Long id, @Valid @RequestBody VigenciaRequest r) {
        TributoRetencao t = tributo(id);
        t.retomar(r.inicio(), r.motivo(), LocalDate.now());
        return TributoDto.de(tributos.saveAndFlush(t));
    }

    @PostMapping("/{id}/fim")
    TributoDto encerrar(@PathVariable Long id, @Valid @RequestBody FimRequest r) {
        TributoRetencao t = tributo(id);
        t.encerrar(r.aPartirDe(), LocalDate.now());
        return TributoDto.de(t);
    }

    private TributoRetencao tributo(Long id) {
        return tributos.findById(id).orElseThrow(() -> new RecursoNaoEncontradoException("Imposto não encontrado."));
    }
}
