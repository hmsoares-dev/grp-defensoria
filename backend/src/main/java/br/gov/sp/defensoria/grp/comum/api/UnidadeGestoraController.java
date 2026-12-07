package br.gov.sp.defensoria.grp.comum.api;

import br.gov.sp.defensoria.grp.comum.UnidadeGestoraRepository;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/unidades-gestoras")
@Transactional(readOnly = true)
class UnidadeGestoraController {

    private final UnidadeGestoraRepository repositorio;

    UnidadeGestoraController(UnidadeGestoraRepository repositorio) {
        this.repositorio = repositorio;
    }

    @GetMapping
    List<UnidadeGestoraDto> listar() {
        return repositorio.findAllByAtivaTrueOrderByCodigoAsc().stream()
                .map(u -> new UnidadeGestoraDto(u.getId(), u.getCodigo(), u.getNome()))
                .toList();
    }

    record UnidadeGestoraDto(Long id, String codigo, String nome) {
    }
}
