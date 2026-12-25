package br.gov.sp.defensoria.grp.comum.regras;

import br.gov.sp.defensoria.grp.comum.acesso.AcessoUsuario;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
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

/** Regras do sistema (Tabelas). Todos consultam, porque as telas explicam a regra em vigor; só Administrador muda. */
@RestController
@RequestMapping("/api/v1/regras-sistema")
class RegraSistemaController {

    private final RegrasDoSistema servico;
    private final VigenciaRegraRepository vigencias;

    RegraSistemaController(RegrasDoSistema servico, VigenciaRegraRepository vigencias) {
        this.servico = servico;
        this.vigencias = vigencias;
    }

    record VigenciaDto(Long id, String valor, LocalDate inicio, LocalDate fim, String motivo, String registradoPor,
                       Instant registradoEm) {
        static VigenciaDto de(VigenciaRegra v) {
            return new VigenciaDto(v.getId(), v.getValor(), v.getInicio(), v.getFim(), v.getMotivo(),
                    v.getCriadoPor(), v.getCriadoEm());
        }
    }

    record NumeroDto(BigDecimal minimo, BigDecimal maximo, int casas, RegraSistema.Unidade unidade, String textoUnidade) {
        static NumeroDto de(RegraSistema.Numero n) {
            return n == null ? null : new NumeroDto(n.minimo(), n.maximo(), n.casas(), n.unidade(), n.unidade().texto());
        }
    }

    /** numero: preenchido na regra de informar um número, que vem sem opções. vigencias: da mais nova para a mais antiga. */
    record RegraDto(RegraSistema codigo, String modulo, String nome, String descricao, List<RegraSistema.Opcao> opcoes,
                    NumeroDto numero, List<VigenciaDto> vigencias) {
    }

    record RegrasDto(boolean podeAlterar, List<RegraDto> regras) {
    }

    record MudancaRequest(
            @NotBlank(message = "Informe a nova regra") String valor,
            @NotNull(message = "Informe a data") LocalDate inicio,
            @NotBlank(message = "Informe o motivo") @Size(max = 500, message = "Máximo de 500 caracteres") String motivo) {
    }

    @GetMapping
    RegrasDto listar(HttpServletRequest requisicao) {
        List<VigenciaRegra> todas = vigencias.findAllByOrderByInicioDesc();
        return new RegrasDto(
                requisicao.getAttribute(AcessoUsuario.class.getName()) instanceof AcessoUsuario a && a.administrador(),
                Arrays.stream(RegraSistema.values()).map(r -> new RegraDto(r, r.grupo(), r.nome(),
                        r.descricao(), r.opcoes(), NumeroDto.de(r.numero()),
                        todas.stream().filter(v -> v.getRegra() == r).map(VigenciaDto::de).toList())).toList());
    }

    @PostMapping("/{regra}/vigencias")
    @ResponseStatus(HttpStatus.CREATED)
    VigenciaDto mudar(@PathVariable RegraSistema regra, @Valid @RequestBody MudancaRequest r) {
        return VigenciaDto.de(servico.mudar(regra, r.valor(), r.inicio(), r.motivo()));
    }

    @DeleteMapping("/{regra}/vigencias/marcada")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void cancelar(@PathVariable RegraSistema regra) {
        servico.cancelar(regra);
    }
}
