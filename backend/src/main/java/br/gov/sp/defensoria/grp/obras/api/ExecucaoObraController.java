package br.gov.sp.defensoria.grp.obras.api;

import br.gov.sp.defensoria.grp.comum.Versao;
import br.gov.sp.defensoria.grp.contratos.ContratosParaObras.Contrato;
import br.gov.sp.defensoria.grp.obras.aplicacao.CronogramaService;
import br.gov.sp.defensoria.grp.obras.aplicacao.CronogramaService.Cronograma;
import br.gov.sp.defensoria.grp.obras.aplicacao.CronogramaService.Parcela;
import br.gov.sp.defensoria.grp.obras.aplicacao.DiarioService;
import br.gov.sp.defensoria.grp.obras.aplicacao.MedicaoService;
import br.gov.sp.defensoria.grp.obras.aplicacao.MedicaoService.Boletim;
import br.gov.sp.defensoria.grp.obras.aplicacao.MedicaoService.Linha;
import br.gov.sp.defensoria.grp.obras.aplicacao.MedicaoService.Resumo;
import br.gov.sp.defensoria.grp.obras.aplicacao.ObrasService;
import br.gov.sp.defensoria.grp.obras.dominio.ItemPlanilha;
import br.gov.sp.defensoria.grp.obras.dominio.Medicao;
import br.gov.sp.defensoria.grp.obras.dominio.Obra;
import br.gov.sp.defensoria.grp.obras.dominio.RegistroDiario;
import br.gov.sp.defensoria.grp.obras.dominio.RegistroDiario.Clima;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Gestão interna da obra (não vai ao TCE-SP): cronograma físico-financeiro, medições e diário de obra. */
@RestController
@RequestMapping("/api/v1/obras/{id:\\d+}")
@Transactional
class ExecucaoObraController {

    private final ObrasService obras;
    private final CronogramaService cronogramas;
    private final MedicaoService medicoes;
    private final DiarioService diario;

    ExecucaoObraController(ObrasService obras, CronogramaService cronogramas, MedicaoService medicoes,
                           DiarioService diario) {
        this.obras = obras;
        this.cronogramas = cronogramas;
        this.medicoes = medicoes;
        this.diario = diario;
    }

    // ---------- Cronograma ----------

    record CronogramaRequest(@NotNull(message = "Informe os valores do cronograma") List<Parcela> parcelas) {
    }

    @GetMapping("/cronograma")
    Cronograma cronograma(@PathVariable Long id) {
        return cronogramas.consultar(id);
    }

    @PutMapping("/cronograma")
    Cronograma salvarCronograma(@PathVariable Long id, @Valid @RequestBody CronogramaRequest r) {
        return cronogramas.salvar(id, r.parcelas());
    }

    // ---------- Medições ----------

    record MedicaoDto(Long id, int numero, LocalDate periodoInicio, LocalDate periodoFim, String observacao,
                      Medicao.Situacao situacao, BigDecimal valor, BigDecimal valorAcumulado,
                      BigDecimal percentualAcumulado, Instant aprovadaEm, String aprovadaPor, Instant criadoEm,
                      String criadoPor, Versao versao) {
        static MedicaoDto de(Resumo r) {
            Medicao m = r.medicao();
            return new MedicaoDto(m.getId(), m.getNumero(), m.getPeriodoInicio(), m.getPeriodoFim(),
                    m.getObservacao(), m.getSituacao(), r.valor(), r.valorAcumulado(), r.percentualAcumulado(),
                    m.getAprovadaEm(), m.getAprovadaPor(), m.getCriadoEm(), m.getCriadoPor(), Versao.de(m));
        }
    }

    record LinhaDto(Long itemId, String etapa, String subetapa, String codigo, String descricao, String unidade,
                    BigDecimal quantidadeContratada, BigDecimal precoUnitario, BigDecimal anterior, BigDecimal nesta,
                    BigDecimal acumulado, BigDecimal saldo, BigDecimal valorNesta, BigDecimal valorAcumulado) {
        static LinhaDto de(Linha l) {
            ItemPlanilha.Linha p = l.item().linha();
            return new LinhaDto(l.item().getId(), p.etapa(), p.subetapa(), p.codigo(), p.descricao(), p.unidade(),
                    p.quantidade(), p.precoUnitario(), l.anterior(), l.nesta(), l.acumulado(), l.saldo(),
                    l.valorNesta(), l.valorAcumulado());
        }
    }

    record BoletimDto(MedicaoDto medicao, List<LinhaDto> linhas, BigDecimal valorContratado) {
        static BoletimDto de(Boletim b) {
            return new BoletimDto(MedicaoDto.de(b.resumo()), b.linhas().stream().map(LinhaDto::de).toList(),
                    b.valorContratado());
        }
    }

    record QuantidadeRequest(@NotNull Long itemId, BigDecimal quantidade) {
    }

    record MedicaoRequest(LocalDate periodoInicio, LocalDate periodoFim, String observacao,
                          List<@Valid QuantidadeRequest> itens) {
        Map<Long, BigDecimal> quantidades() {
            Map<Long, BigDecimal> m = new LinkedHashMap<>();
            if (itens != null) {
                itens.forEach(i -> m.merge(i.itemId(), i.quantidade() == null ? BigDecimal.ZERO : i.quantidade(),
                        BigDecimal::add));
            }
            return m;
        }
    }

    @GetMapping("/medicoes")
    List<MedicaoDto> medicoes(@PathVariable Long id) {
        return medicoes.listar(id).stream().map(MedicaoDto::de).toList();
    }

    /** Itens da planilha com o que já foi medido, para lançar uma medição nova. */
    @GetMapping("/medicoes/nova")
    List<LinhaDto> novaMedicao(@PathVariable Long id) {
        return medicoes.linhasNova(id).stream().map(LinhaDto::de).toList();
    }

    @GetMapping("/medicoes/{medicaoId:\\d+}")
    BoletimDto medicao(@PathVariable Long id, @PathVariable Long medicaoId) {
        return BoletimDto.de(medicoes.boletim(id, medicaoId));
    }

    @PostMapping("/medicoes")
    @ResponseStatus(HttpStatus.CREATED)
    BoletimDto incluirMedicao(@PathVariable Long id, @Valid @RequestBody MedicaoRequest r) {
        Medicao m = medicoes.incluir(id, r.periodoInicio(), r.periodoFim(), r.observacao(), r.quantidades());
        return BoletimDto.de(medicoes.boletim(id, m.getId()));
    }

    @PutMapping("/medicoes/{medicaoId:\\d+}")
    BoletimDto alterarMedicao(@PathVariable Long id, @PathVariable Long medicaoId,
                              @Valid @RequestBody MedicaoRequest r) {
        medicoes.alterar(id, medicaoId, r.periodoInicio(), r.periodoFim(), r.observacao(), r.quantidades());
        return BoletimDto.de(medicoes.boletim(id, medicaoId));
    }

    /** Aprovar: Gestor ou Administrador (ver SegurancaConfig). */
    @PostMapping("/medicoes/{medicaoId:\\d+}/aprovacao")
    BoletimDto aprovarMedicao(@PathVariable Long id, @PathVariable Long medicaoId) {
        medicoes.aprovar(id, medicaoId);
        return BoletimDto.de(medicoes.boletim(id, medicaoId));
    }

    /** Reabrir uma medição aprovada: só o Administrador (ver SegurancaConfig). */
    @PostMapping("/medicoes/{medicaoId:\\d+}/reabertura")
    BoletimDto reabrirMedicao(@PathVariable Long id, @PathVariable Long medicaoId) {
        medicoes.reabrir(id, medicaoId);
        return BoletimDto.de(medicoes.boletim(id, medicaoId));
    }

    @DeleteMapping("/medicoes/{medicaoId:\\d+}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluirMedicao(@PathVariable Long id, @PathVariable Long medicaoId) {
        medicoes.excluir(id, medicaoId);
    }

    @GetMapping("/medicoes/{medicaoId:\\d+}/boletim")
    ResponseEntity<byte[]> boletim(@PathVariable Long id, @PathVariable Long medicaoId) {
        Obra o = obras.obra(id);
        Contrato c = obras.contrato(o);
        Medicao m = medicoes.medicao(id, medicaoId);
        String titulo = "Obra: " + o.getNome() + "   Contrato nº " + c.numeroAno();
        byte[] conteudo = medicoes.boletimXlsx(id, medicaoId, titulo);
        String nome = "boletim-medicao-" + m.getNumero() + "-contrato-" + c.numeroAno().replace('/', '-') + ".xlsx";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(nome).build().toString())
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(conteudo);
    }

    // ---------- Diário de obra ----------

    record RegistroDto(Long id, LocalDate data, Clima climaManha, Clima climaTarde, int trabalhadores,
                       String atividades, String ocorrencias, String responsavel, Instant criadoEm, String criadoPor,
                       Instant alteradoEm, String alteradoPor, Versao versao) {
        static RegistroDto de(RegistroDiario r) {
            return new RegistroDto(r.getId(), r.getData(), r.getClimaManha(), r.getClimaTarde(), r.getTrabalhadores(),
                    r.getAtividades(), r.getOcorrencias(), r.getResponsavel(), r.getCriadoEm(), r.getCriadoPor(),
                    r.getAlteradoEm(), r.getAlteradoPor(), Versao.de(r));
        }
    }

    record RegistroRequest(LocalDate data, Clima climaManha, Clima climaTarde, Integer trabalhadores,
                           String atividades, String ocorrencias, String responsavel) {
        DiarioService.Dados dados() {
            return new DiarioService.Dados(data, climaManha, climaTarde, trabalhadores, atividades, ocorrencias,
                    responsavel);
        }
    }

    @GetMapping("/diario")
    List<RegistroDto> diario(@PathVariable Long id) {
        return diario.listar(id).stream().map(RegistroDto::de).toList();
    }

    @PostMapping("/diario")
    @ResponseStatus(HttpStatus.CREATED)
    RegistroDto incluirRegistro(@PathVariable Long id, @RequestBody RegistroRequest r) {
        return RegistroDto.de(diario.incluir(id, r.dados()));
    }

    @PutMapping("/diario/{registroId:\\d+}")
    RegistroDto alterarRegistro(@PathVariable Long id, @PathVariable Long registroId, @RequestBody RegistroRequest r) {
        return RegistroDto.de(diario.alterar(id, registroId, r.dados()));
    }

    @DeleteMapping("/diario/{registroId:\\d+}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluirRegistro(@PathVariable Long id, @PathVariable Long registroId) {
        diario.excluir(id, registroId);
    }
}
