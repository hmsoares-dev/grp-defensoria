package br.gov.sp.defensoria.grp.contratos.api;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.Versao;
import br.gov.sp.defensoria.grp.contratos.aplicacao.DespesaSemContratoService;
import br.gov.sp.defensoria.grp.contratos.aplicacao.DespesaSemContratoService.DadosDespesa;
import br.gov.sp.defensoria.grp.contratos.api.ContratoController.AnexoDto;
import br.gov.sp.defensoria.grp.contratos.api.ContratoController.FornecedorRef;
import br.gov.sp.defensoria.grp.contratos.api.ContratoController.Ref;
import br.gov.sp.defensoria.grp.contratos.api.ContratoController.UnidadeRef;
import br.gov.sp.defensoria.grp.contratos.dominio.DespesaSemContrato;
import br.gov.sp.defensoria.grp.contratos.dominio.SituacaoDespesa;
import br.gov.sp.defensoria.grp.contratos.infra.DespesaFiltros;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Despesa sem contrato: pesquisa, cadastro e anexos. Empenhos e o resto da execução ficam no ExecucaoController. */
@RestController
@RequestMapping("/api/v1/despesas-sem-contrato")
class DespesaSemContratoController {

    private final DespesaSemContratoService servico;

    DespesaSemContratoController(DespesaSemContratoService servico) {
        this.servico = servico;
    }

    private static UnidadeRef ug(DespesaSemContrato d) {
        var u = d.getUnidadeGestora();
        return new UnidadeRef(u.getId(), u.getCodigo(), u.getNome());
    }

    private static List<FornecedorRef> fornecedores(DespesaSemContrato d) {
        return d.getFornecedores().stream().map(FornecedorRef::de)
                .sorted(Comparator.comparing(FornecedorRef::nome)).toList();
    }

    private static List<Ref> centros(DespesaSemContrato d) {
        return d.getCentrosCusto().stream().map(Ref::de).sorted(Comparator.comparing(Ref::descricao)).toList();
    }

    private static Instant alteradoEm(DespesaSemContrato d) {
        return d.getAlteradoEm() != null ? d.getAlteradoEm() : d.getCriadoEm();
    }

    private static String alteradoPor(DespesaSemContrato d) {
        return d.getAlteradoPor() != null ? d.getAlteradoPor() : d.getCriadoPor();
    }

    // ---------- Pesquisa ----------

    record DespesaResumoDto(Long id, UnidadeRef unidadeGestora, String processoAdministrativo,
                            String processoPagamento, List<FornecedorRef> fornecedores, Ref classificacao,
                            SituacaoDespesa situacao, String objeto, BigDecimal empenhado, List<Ref> centrosCusto,
                            Instant alteradoEm, String alteradoPor) {
    }

    @GetMapping
    @Transactional(readOnly = true)
    List<DespesaResumoDto> pesquisar(@RequestParam(required = false) Long unidadeGestoraId,
                                     @RequestParam(required = false) String fornecedor,
                                     @RequestParam(required = false) String processo,
                                     @RequestParam(required = false) List<SituacaoDespesa> situacao,
                                     @RequestParam(required = false) Long classificacaoId,
                                     @RequestParam(required = false) Long centroCustoId) {
        var p = servico.pesquisar(new DespesaFiltros(unidadeGestoraId, fornecedor, processo, situacao, classificacaoId,
                centroCustoId));
        return p.despesas().stream().map(d -> new DespesaResumoDto(d.getId(), ug(d), d.getProcessoAdministrativo(),
                d.getProcessoPagamento(), fornecedores(d), Ref.de(d.getClassificacao()), d.getSituacao(), d.getObjeto(),
                p.empenhado().getOrDefault(d.getId(), BigDecimal.ZERO), centros(d), alteradoEm(d), alteradoPor(d)))
                .toList();
    }

    // ---------- Cadastro ----------

    record DespesaDto(Long id, UnidadeRef unidadeGestora, String processoAdministrativo, String processoPagamento,
                      SituacaoDespesa situacao, String objeto, String justificativa, Ref classificacao,
                      List<FornecedorRef> fornecedores, List<Ref> centrosCusto, BigDecimal empenhado,
                      Instant criadoEm, String criadoPor, Instant alteradoEm, String alteradoPor, Versao versao) {
    }

    private DespesaDto dto(DespesaSemContrato d) {
        return new DespesaDto(d.getId(), ug(d), d.getProcessoAdministrativo(), d.getProcessoPagamento(),
                d.getSituacao(), d.getObjeto(), d.getJustificativa(), Ref.de(d.getClassificacao()), fornecedores(d),
                centros(d), servico.empenhado(d.getId()), d.getCriadoEm(), d.getCriadoPor(), alteradoEm(d),
                alteradoPor(d), Versao.de(d));
    }

    record DespesaRequest(
            @NotNull(message = "Informe a Unidade Gestora") Long unidadeGestoraId,
            @NotBlank(message = "Informe o processo administrativo")
            @Size(max = 30, message = "No máximo 30 caracteres") String processoAdministrativo,
            @Size(max = 30, message = "No máximo 30 caracteres") String processoPagamento,
            @NotNull(message = "Informe o status") SituacaoDespesa situacao,
            @NotBlank(message = "Informe o objeto") @Size(max = 2000, message = "No máximo 2000 caracteres") String objeto,
            @Size(max = 2000, message = "No máximo 2000 caracteres") String justificativa,
            Long classificacaoId,
            @NotEmpty(message = "Informe ao menos um fornecedor") List<Long> fornecedorIds,
            List<Long> centroCustoIds) {

        DadosDespesa dados() {
            return new DadosDespesa(unidadeGestoraId, processoAdministrativo, processoPagamento, situacao, objeto,
                    justificativa, classificacaoId, fornecedorIds, centroCustoIds);
        }
    }

    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    DespesaDto consultar(@PathVariable Long id) {
        return dto(servico.despesa(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    DespesaDto incluir(@Valid @RequestBody DespesaRequest r) {
        return dto(servico.incluir(r.dados()));
    }

    @PutMapping("/{id}")
    @Transactional
    DespesaDto alterar(@PathVariable Long id, @Valid @RequestBody DespesaRequest r) {
        return dto(servico.alterar(id, r.dados()));
    }

    // ---------- Anexos ----------

    @GetMapping("/{id}/anexos")
    @Transactional(readOnly = true)
    List<AnexoDto> anexos(@PathVariable Long id) {
        return servico.anexos(id).stream().map(AnexoDto::de).toList();
    }

    @PostMapping(path = "/{id}/anexos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    AnexoDto incluirAnexo(@PathVariable Long id, @RequestParam String titulo, @RequestParam Long tipoAnexoId,
                          @RequestPart("arquivo") MultipartFile arquivo) throws IOException {
        if (titulo.isBlank()) {
            throw new RegraNegocioException("Informe o título do anexo.");
        }
        if (titulo.length() > 200) {
            throw new RegraNegocioException("O título tem no máximo 200 caracteres.");
        }
        return AnexoDto.de(servico.incluirAnexo(id, titulo, tipoAnexoId, arquivo.getOriginalFilename(),
                arquivo.getContentType(), arquivo.getBytes()));
    }
}
