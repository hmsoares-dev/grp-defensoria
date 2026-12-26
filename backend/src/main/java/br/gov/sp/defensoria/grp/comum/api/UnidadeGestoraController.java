package br.gov.sp.defensoria.grp.comum.api;

import br.gov.sp.defensoria.grp.comum.Documento;
import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.UnidadeGestora;
import br.gov.sp.defensoria.grp.comum.UnidadeGestora.UsoModulo;
import br.gov.sp.defensoria.grp.comum.UnidadeGestoraRepository;
import br.gov.sp.defensoria.grp.comum.Versao;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Unidades Gestoras.
 * <ul>
 *   <li>/unidades-gestoras: lista para escolher nas telas (só ativas; com ?modulo=, só as marcadas para ele);</li>
 *   <li>/tabelas/unidades-gestoras: cadastro completo do módulo Tabelas (só Administrador).</li>
 * </ul>
 */
@RestController
class UnidadeGestoraController {

    private final UnidadeGestoraRepository repositorio;

    UnidadeGestoraController(UnidadeGestoraRepository repositorio) {
        this.repositorio = repositorio;
    }

    record UnidadeGestoraDto(Long id, String codigo, String nome, String sigla) {
    }

    record UnidadeGestoraCadastroDto(Long id, String codigo, String nome, String sigla, String cnpj, boolean ativa,
            boolean usaReceita, boolean usaOrcamento, boolean usaContratos, Integer audespMunicipio,
            Integer audespEntidade, Versao versao) {
        static UnidadeGestoraCadastroDto de(UnidadeGestora u) {
            return new UnidadeGestoraCadastroDto(u.getId(), u.getCodigo(), u.getNome(), u.getSigla(), u.getCnpj(),
                    u.isAtiva(), u.isUsaReceita(), u.isUsaOrcamento(), u.isUsaContratos(), u.getAudespMunicipio(),
                    u.getAudespEntidade(), Versao.de(u));
        }
    }

    record NovaUnidadeRequest(
            @NotBlank(message = "Informe o código da UG")
            @Pattern(regexp = "^\\d{6}$", message = "O código da UG tem 6 números (ex.: 420101)")
            String codigo,
            @NotBlank(message = "Informe o nome") @Size(max = 200, message = "Nome: no máximo 200 caracteres")
            String nome,
            @Size(max = 20, message = "Sigla: no máximo 20 caracteres") String sigla,
            @Size(max = 20, message = "CNPJ inválido") String cnpj,
            Boolean usaReceita, Boolean usaOrcamento, Boolean usaContratos,
            @Min(value = 1, message = "Código do município no Audesp: de 1 a 9999")
            @Max(value = 9999, message = "Código do município no Audesp: de 1 a 9999") Integer audespMunicipio,
            @Min(value = 1, message = "Código da entidade no Audesp: de 1 a 99999")
            @Max(value = 99999, message = "Código da entidade no Audesp: de 1 a 99999") Integer audespEntidade) {
    }

    record AlterarUnidadeRequest(
            @NotBlank(message = "Informe o nome") @Size(max = 200, message = "Nome: no máximo 200 caracteres")
            String nome,
            @Size(max = 20, message = "Sigla: no máximo 20 caracteres") String sigla,
            @Size(max = 20, message = "CNPJ inválido") String cnpj,
            Boolean ativa, Boolean usaReceita, Boolean usaOrcamento, Boolean usaContratos,
            @Min(value = 1, message = "Código do município no Audesp: de 1 a 9999")
            @Max(value = 9999, message = "Código do município no Audesp: de 1 a 9999") Integer audespMunicipio,
            @Min(value = 1, message = "Código da entidade no Audesp: de 1 a 99999")
            @Max(value = 99999, message = "Código da entidade no Audesp: de 1 a 99999") Integer audespEntidade) {
    }

    @GetMapping("/api/v1/unidades-gestoras")
    @Transactional(readOnly = true)
    List<UnidadeGestoraDto> listar(@RequestParam(required = false) String modulo) {
        UsoModulo uso = modulo == null ? null : usoModulo(modulo);
        return repositorio.findAllByAtivaTrueOrderByCodigoAsc().stream()
                .filter(u -> uso == null || u.disponivelEm(uso))
                .map(u -> new UnidadeGestoraDto(u.getId(), u.getCodigo(), u.getNome(), u.getSigla()))
                .toList();
    }

    @GetMapping("/api/v1/tabelas/unidades-gestoras")
    @Transactional(readOnly = true)
    List<UnidadeGestoraCadastroDto> cadastro() {
        return repositorio.findAllByOrderByCodigoAsc().stream().map(UnidadeGestoraCadastroDto::de).toList();
    }

    @PostMapping("/api/v1/tabelas/unidades-gestoras")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    UnidadeGestoraCadastroDto incluir(@Valid @RequestBody NovaUnidadeRequest r) {
        String codigo = r.codigo().trim();
        if (repositorio.existsByCodigo(codigo)) {
            throw new RegraNegocioException("Já existe uma Unidade Gestora com o código " + codigo + ".");
        }
        UnidadeGestora u = new UnidadeGestora(codigo, r.nome().trim());
        u.alterar(r.nome().trim(), texto(r.sigla()), Documento.exigirCnpj(r.cnpj(), "CNPJ"), true,
                sim(r.usaReceita()), sim(r.usaOrcamento()), sim(r.usaContratos()));
        u.definirAudesp(r.audespMunicipio(), r.audespEntidade());
        return UnidadeGestoraCadastroDto.de(repositorio.save(u));
    }

    @PutMapping("/api/v1/tabelas/unidades-gestoras/{id}")
    @Transactional
    UnidadeGestoraCadastroDto alterar(@PathVariable Long id, @Valid @RequestBody AlterarUnidadeRequest r) {
        UnidadeGestora u = repositorio.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Unidade Gestora não encontrada."));
        u.alterar(r.nome().trim(), texto(r.sigla()), Documento.exigirCnpj(r.cnpj(), "CNPJ"), sim(r.ativa()),
                sim(r.usaReceita()), sim(r.usaOrcamento()), sim(r.usaContratos()));
        u.definirAudesp(r.audespMunicipio(), r.audespEntidade());
        return UnidadeGestoraCadastroDto.de(u);
    }

    private static UsoModulo usoModulo(String modulo) {
        try {
            return UsoModulo.valueOf(modulo.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new RegraNegocioException("Módulo inválido: " + modulo + ".");
        }
    }

    /** Campo não informado vale "sim" (padrão de uma UG nova). */
    private static boolean sim(Boolean valor) {
        return valor == null || valor;
    }

    private static String texto(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim().toUpperCase(Locale.ROOT);
    }
}
