package br.gov.sp.defensoria.grp.contratos.api;

import br.gov.sp.defensoria.grp.comum.Versao;
import br.gov.sp.defensoria.grp.contratos.aplicacao.ContratosService;
import br.gov.sp.defensoria.grp.contratos.dominio.Fornecedor;
import br.gov.sp.defensoria.grp.contratos.dominio.TipoPessoa;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/fornecedores")
class FornecedorController {

    private final ContratosService servico;

    FornecedorController(ContratosService servico) {
        this.servico = servico;
    }

    record FornecedorDto(Long id, TipoPessoa tipoPessoa, String documento, String nome, String nomeFantasia,
                         String inscricaoEstadual, String inscricaoMunicipal, String email, String telefone,
                         String cep, String logradouro, String numero, String complemento, String bairro,
                         String municipio, String uf, boolean ativo, Instant alteradoEm, String alteradoPor, Versao versao) {
        static FornecedorDto de(Fornecedor f) {
            return new FornecedorDto(f.getId(), f.getTipoPessoa(), f.getDocumento(), f.getNome(), f.getNomeFantasia(),
                    f.getInscricaoEstadual(), f.getInscricaoMunicipal(), f.getEmail(), f.getTelefone(), f.getCep(),
                    f.getLogradouro(), f.getNumero(), f.getComplemento(), f.getBairro(), f.getMunicipio(), f.getUf(),
                    f.isAtivo(), f.getAlteradoEm() != null ? f.getAlteradoEm() : f.getCriadoEm(),
                    f.getAlteradoPor() != null ? f.getAlteradoPor() : f.getCriadoPor(), Versao.de(f));
        }
    }

    record FornecedorRequest(
            @NotNull(message = "Informe se é pessoa jurídica ou física") TipoPessoa tipoPessoa,
            @NotBlank(message = "Informe o CPF ou CNPJ") @Size(max = 20, message = "Documento inválido") String documento,
            @NotBlank(message = "Informe o nome") @Size(max = 200, message = "No máximo 200 caracteres") String nome,
            @Size(max = 200, message = "No máximo 200 caracteres") String nomeFantasia,
            @Size(max = 30, message = "No máximo 30 caracteres") String inscricaoEstadual,
            @Size(max = 30, message = "No máximo 30 caracteres") String inscricaoMunicipal,
            @Email(message = "E-mail inválido") @Size(max = 150, message = "No máximo 150 caracteres") String email,
            @Size(max = 30, message = "No máximo 30 caracteres") String telefone,
            @Size(max = 9, message = "CEP inválido") String cep,
            @Size(max = 200, message = "No máximo 200 caracteres") String logradouro,
            @Size(max = 20, message = "No máximo 20 caracteres") String numero,
            @Size(max = 100, message = "No máximo 100 caracteres") String complemento,
            @Size(max = 100, message = "No máximo 100 caracteres") String bairro,
            @Size(max = 100, message = "No máximo 100 caracteres") String municipio,
            @Size(max = 2, message = "Use a sigla do estado") String uf,
            Boolean ativo) {

        Fornecedor.Dados dados() {
            return new Fornecedor.Dados(tipoPessoa, documento, nome, nomeFantasia, inscricaoEstadual,
                    inscricaoMunicipal, email, telefone, cep, logradouro, numero, complemento, bairro, municipio, uf,
                    ativo == null || ativo);
        }
    }

    @GetMapping
    @Transactional(readOnly = true)
    List<FornecedorDto> pesquisar(@RequestParam(required = false) String termo,
                                  @RequestParam(defaultValue = "false") boolean somenteAtivos) {
        return servico.pesquisarFornecedores(termo, somenteAtivos).stream().map(FornecedorDto::de).toList();
    }

    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    FornecedorDto consultar(@PathVariable Long id) {
        return FornecedorDto.de(servico.fornecedor(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    FornecedorDto incluir(@Valid @RequestBody FornecedorRequest r) {
        return FornecedorDto.de(servico.incluirFornecedor(r.dados()));
    }

    @PutMapping("/{id}")
    @Transactional
    FornecedorDto alterar(@PathVariable Long id, @Valid @RequestBody FornecedorRequest r) {
        return FornecedorDto.de(servico.alterarFornecedor(id, r.dados()));
    }
}
