package br.gov.sp.defensoria.grp.comum.consulta;

import br.gov.sp.defensoria.grp.comum.consulta.ConsultasService.Empresa;
import br.gov.sp.defensoria.grp.comum.consulta.ConsultasService.Endereco;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Preenchimento de formulários a partir do CNPJ ou do CEP. */
@RestController
@RequestMapping("/api/v1/consultas")
class ConsultasController {

    private final ConsultasService servico;

    ConsultasController(ConsultasService servico) {
        this.servico = servico;
    }

    @GetMapping("/cnpj/{cnpj}")
    Empresa cnpj(@PathVariable String cnpj) {
        return servico.cnpj(cnpj);
    }

    @GetMapping("/cep/{cep}")
    Endereco cep(@PathVariable String cep) {
        return servico.endereco(cep);
    }
}
