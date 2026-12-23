package br.gov.sp.defensoria.grp.receita.api;

import br.gov.sp.defensoria.grp.receita.aplicacao.PrevisaoReceitaService;
import br.gov.sp.defensoria.grp.receita.aplicacao.PrevisaoReceitaService.SituacaoMes;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Fechamento de meses da receita (previsto e arrecadado): consulta, fechar e reabrir com motivo (tarefa "Fechamento de meses"). */
@RestController
@RequestMapping("/api/v1/meses-receita")
class MesReceitaController {

    private final PrevisaoReceitaService servico;

    MesReceitaController(PrevisaoReceitaService servico) {
        this.servico = servico;
    }

    record SituacaoRequest(@NotNull(message = "Informe se o mês fica fechado") Boolean fechado,
                           @Size(max = 500, message = "Máximo de 500 caracteres") String motivo) {
    }

    @GetMapping
    @Transactional(readOnly = true)
    List<SituacaoMes> listar(@RequestParam int exercicio) {
        return servico.meses(exercicio);
    }

    @PutMapping("/{exercicio}/{mes}")
    @Transactional
    List<SituacaoMes> definir(@PathVariable int exercicio, @PathVariable int mes,
                              @Valid @RequestBody SituacaoRequest r) {
        return servico.definirMes(exercicio, mes, r.fechado(), r.motivo());
    }
}
