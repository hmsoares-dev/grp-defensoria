package br.gov.sp.defensoria.grp.comum.regras;

import br.gov.sp.defensoria.grp.comum.acesso.AcessoUsuario;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Calendário de dias sem expediente (Tabelas). Todos consultam; só o Administrador muda. */
@RestController
@RequestMapping("/api/v1/dias-nao-uteis")
class DiaNaoUtilController {

    private final DiasUteis servico;

    DiaNaoUtilController(DiasUteis servico) {
        this.servico = servico;
    }

    record DiaDto(Long id, String nome, DiaNaoUtil.Tipo tipo, Short dia, Short mes, Short diasDaPascoa, LocalDate inicio,
                  LocalDate fim, String motivo, String motivoFim, String registradoPor, Instant registradoEm) {
        static DiaDto de(DiaNaoUtil d) {
            return new DiaDto(d.getId(), d.getNome(), d.getTipo(), d.getDia(), d.getMes(), d.getDiasDaPascoa(),
                    d.getInicio(), d.getFim(), d.getMotivo(), d.getMotivoFim(), d.getCriadoPor(), d.getCriadoEm());
        }
    }

    record CalendarioDto(boolean podeAlterar, List<DiaDto> dias) {
    }

    record DiaRequest(
            @NotBlank(message = "Informe o nome") @Size(max = 100, message = "No máximo 100 caracteres") String nome,
            @NotNull(message = "Informe quando o dia cai") DiaNaoUtil.Tipo tipo,
            Integer dia, Integer mes, Integer diasDaPascoa, LocalDate data, LocalDate inicio,
            @NotBlank(message = "Informe o motivo") @Size(max = 500, message = "No máximo 500 caracteres") String motivo) {
    }

    record FimRequest(
            @NotNull(message = "Informe a data") LocalDate aPartirDe,
            @NotBlank(message = "Informe o motivo") @Size(max = 500, message = "No máximo 500 caracteres") String motivo) {
    }

    @GetMapping
    CalendarioDto listar(HttpServletRequest requisicao) {
        return new CalendarioDto(
                requisicao.getAttribute(AcessoUsuario.class.getName()) instanceof AcessoUsuario a && a.administrador(),
                servico.cadastrados().stream().map(DiaDto::de).toList());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    DiaDto incluir(@Valid @RequestBody DiaRequest r) {
        return DiaDto.de(servico.incluir(new DiaNaoUtil.Dados(r.nome(), r.tipo(), r.dia(), r.mes(), r.diasDaPascoa(),
                r.data(), r.inicio(), r.motivo())));
    }

    @PostMapping("/{id}/fim")
    DiaDto encerrar(@PathVariable Long id, @Valid @RequestBody FimRequest r) {
        return DiaDto.de(servico.encerrar(id, r.aPartirDe(), r.motivo()));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluir(@PathVariable Long id) {
        servico.excluir(id);
    }
}
