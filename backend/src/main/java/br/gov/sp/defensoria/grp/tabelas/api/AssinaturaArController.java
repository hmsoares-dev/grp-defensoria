package br.gov.sp.defensoria.grp.tabelas.api;

import br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException;
import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.UnidadeGestora;
import br.gov.sp.defensoria.grp.comum.UnidadeGestoraRepository;
import br.gov.sp.defensoria.grp.comum.Versao;
import br.gov.sp.defensoria.grp.tabelas.dominio.AssinanteAr;
import br.gov.sp.defensoria.grp.tabelas.dominio.SubstituicaoAr;
import br.gov.sp.defensoria.grp.tabelas.infra.AssinanteArRepository;
import br.gov.sp.defensoria.grp.tabelas.infra.SubstituicaoArRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Autorização de Reserva para assinatura: configuração (quem assina por UG) e substituições. */
@RestController
class AssinaturaArController {

    private final AssinanteArRepository assinantes;
    private final SubstituicaoArRepository substituicoes;
    private final UnidadeGestoraRepository ugs;

    AssinaturaArController(AssinanteArRepository assinantes, SubstituicaoArRepository substituicoes,
                           UnidadeGestoraRepository ugs) {
        this.assinantes = assinantes;
        this.substituicoes = substituicoes;
        this.ugs = ugs;
    }

    record AssinanteDto(Long id, Long unidadeGestoraId, String unidadeGestora, String nome, String cargo,
                        LocalDate inicio, LocalDate fim, Versao versao) {
    }

    record SubstituicaoDto(Long id, Long assinanteId, String assinante, String unidadeGestora, String nome,
                           String cargo, LocalDate inicio, LocalDate fim, String motivo, Versao versao) {
    }

    record AssinanteRequest(
            @NotNull(message = "Informe a Unidade Gestora") Long unidadeGestoraId,
            @NotBlank(message = "Informe o nome") @Size(max = 200, message = "No máximo 200 caracteres") String nome,
            @NotBlank(message = "Informe o cargo") @Size(max = 200, message = "No máximo 200 caracteres") String cargo,
            @NotNull(message = "Informe o início da validade") LocalDate inicio,
            LocalDate fim) {
    }

    record SubstituicaoRequest(
            @NotNull(message = "Informe quem é substituído") Long assinanteId,
            @NotBlank(message = "Informe o nome") @Size(max = 200, message = "No máximo 200 caracteres") String nome,
            @NotBlank(message = "Informe o cargo") @Size(max = 200, message = "No máximo 200 caracteres") String cargo,
            @NotNull(message = "Informe o início") LocalDate inicio,
            @NotNull(message = "Informe o fim") LocalDate fim,
            @Size(max = 500, message = "Motivo: no máximo 500 caracteres") String motivo) {
    }

    // ---------- Configuração ----------

    @GetMapping("/api/v1/tabelas/assinantes-ar")
    @Transactional(readOnly = true)
    List<AssinanteDto> assinantes() {
        Map<Long, String> nomesUg = nomesUg();
        return assinantes.findAll().stream()
                .sorted(Comparator.comparing(AssinanteAr::getInicio).reversed())
                .map(a -> dto(a, nomesUg)).toList();
    }

    @PostMapping("/api/v1/tabelas/assinantes-ar")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    AssinanteDto incluirAssinante(@Valid @RequestBody AssinanteRequest r) {
        AssinanteAr a = new AssinanteAr();
        preencher(a, r);
        return dto(assinantes.save(a), nomesUg());
    }

    @PutMapping("/api/v1/tabelas/assinantes-ar/{id}")
    @Transactional
    AssinanteDto alterarAssinante(@PathVariable Long id, @Valid @RequestBody AssinanteRequest r) {
        AssinanteAr a = assinantes.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Assinante não encontrado."));
        preencher(a, r);
        return dto(a, nomesUg());
    }

    private void preencher(AssinanteAr a, AssinanteRequest r) {
        if (!ugs.existsById(r.unidadeGestoraId())) {
            throw new RegraNegocioException("Unidade Gestora não encontrada.");
        }
        periodoValido(r.inicio(), r.fim());
        a.alterar(r.unidadeGestoraId(), r.nome().trim(), r.cargo().trim(), r.inicio(), r.fim());
    }

    // ---------- Substituição ----------

    @GetMapping("/api/v1/tabelas/substituicoes-ar")
    @Transactional(readOnly = true)
    List<SubstituicaoDto> substituicoes() {
        Map<Long, String> nomesUg = nomesUg();
        Map<Long, AssinanteAr> porId = assinantes.findAll().stream()
                .collect(Collectors.toMap(AssinanteAr::getId, Function.identity()));
        return substituicoes.findAll().stream()
                .sorted(Comparator.comparing(SubstituicaoAr::getInicio).reversed())
                .map(s -> dto(s, porId.get(s.getAssinanteId()), nomesUg)).toList();
    }

    @PostMapping("/api/v1/tabelas/substituicoes-ar")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    SubstituicaoDto incluirSubstituicao(@Valid @RequestBody SubstituicaoRequest r) {
        SubstituicaoAr s = new SubstituicaoAr();
        AssinanteAr titular = preencher(s, r);
        return dto(substituicoes.save(s), titular, nomesUg());
    }

    @PutMapping("/api/v1/tabelas/substituicoes-ar/{id}")
    @Transactional
    SubstituicaoDto alterarSubstituicao(@PathVariable Long id, @Valid @RequestBody SubstituicaoRequest r) {
        SubstituicaoAr s = substituicoes.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Substituição não encontrada."));
        AssinanteAr titular = preencher(s, r);
        return dto(s, titular, nomesUg());
    }

    private AssinanteAr preencher(SubstituicaoAr s, SubstituicaoRequest r) {
        AssinanteAr titular = assinantes.findById(r.assinanteId())
                .orElseThrow(() -> new RegraNegocioException("Assinante não encontrado."));
        periodoValido(r.inicio(), r.fim());
        String motivo = r.motivo() == null || r.motivo().isBlank() ? null : r.motivo().trim();
        s.alterar(titular.getId(), r.nome().trim(), r.cargo().trim(), r.inicio(), r.fim(), motivo);
        return titular;
    }

    // ---------- apoio ----------

    private static void periodoValido(LocalDate inicio, LocalDate fim) {
        if (fim != null && fim.isBefore(inicio)) {
            throw new RegraNegocioException("O fim da validade não pode ser antes do início.");
        }
    }

    private Map<Long, String> nomesUg() {
        return ugs.findAll().stream().collect(Collectors.toMap(UnidadeGestora::getId,
                u -> u.getCodigo() + (u.getSigla() == null ? "" : " - " + u.getSigla())));
    }

    private static AssinanteDto dto(AssinanteAr a, Map<Long, String> nomesUg) {
        return new AssinanteDto(a.getId(), a.getUnidadeGestoraId(), nomesUg.get(a.getUnidadeGestoraId()), a.getNome(),
                a.getCargo(), a.getInicio(), a.getFim(), Versao.de(a));
    }

    private static SubstituicaoDto dto(SubstituicaoAr s, AssinanteAr titular, Map<Long, String> nomesUg) {
        return new SubstituicaoDto(s.getId(), s.getAssinanteId(), titular == null ? null : titular.getNome(),
                titular == null ? null : nomesUg.get(titular.getUnidadeGestoraId()), s.getNome(), s.getCargo(),
                s.getInicio(), s.getFim(), s.getMotivo(), Versao.de(s));
    }
}
