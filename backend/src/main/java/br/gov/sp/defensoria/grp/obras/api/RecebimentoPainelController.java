package br.gov.sp.defensoria.grp.obras.api;

import br.gov.sp.defensoria.grp.comum.Versao;
import br.gov.sp.defensoria.grp.contratos.ContratosParaObras.Contrato;
import br.gov.sp.defensoria.grp.contratos.ContratosParaObras.Pessoa;
import br.gov.sp.defensoria.grp.obras.aplicacao.ObrasService;
import br.gov.sp.defensoria.grp.obras.aplicacao.ObrasService.GrupoSituacao;
import br.gov.sp.defensoria.grp.obras.aplicacao.PainelObrasService;
import br.gov.sp.defensoria.grp.obras.aplicacao.RecebimentoService;
import br.gov.sp.defensoria.grp.obras.dominio.Recebimento;
import br.gov.sp.defensoria.grp.obras.dominio.Recebimento.Tipo;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Recebimento provisório e definitivo da obra e painel de todas as obras. */
@RestController
@RequestMapping("/api/v1/obras")
@Transactional
class RecebimentoPainelController {

    private final ObrasService obras;
    private final RecebimentoService recebimentos;
    private final PainelObrasService painel;

    RecebimentoPainelController(ObrasService obras, RecebimentoService recebimentos, PainelObrasService painel) {
        this.obras = obras;
        this.recebimentos = recebimentos;
        this.painel = painel;
    }

    // ---------- Recebimento ----------

    record RecebimentoDto(Tipo tipo, LocalDate dataComunicacao, LocalDate dataRecebimento, String responsaveis,
                          String observacao, Integer prazoDefinitivoDias, LocalDate prazoDefinitivo,
                          Integer garantiaAnos, LocalDate garantiaAte, Instant criadoEm, String criadoPor, Versao versao) {
        static RecebimentoDto de(Recebimento r) {
            return r == null ? null : new RecebimentoDto(r.getTipo(), r.getDataComunicacao(), r.getDataRecebimento(),
                    r.getResponsaveis(), r.getObservacao(), r.getPrazoDefinitivoDias(), r.prazoDefinitivo(),
                    r.getGarantiaAnos(), r.garantiaAte(), r.getCriadoEm(), r.getCriadoPor(), Versao.de(r));
        }
    }

    record SituacaoRecebimentoDto(RecebimentoDto provisorio, RecebimentoDto definitivo, List<String> avisos) {
    }

    record RecebimentoRequest(LocalDate dataComunicacao, LocalDate dataRecebimento, String responsaveis,
                              String observacao, Integer prazoDefinitivoDias, Integer garantiaAnos,
                              Boolean registrarEncerramento) {
    }

    private static Tipo tipo(String t) {
        return switch (t) {
            case "provisorio" -> Tipo.PROVISORIO;
            case "definitivo" -> Tipo.DEFINITIVO;
            default -> throw new br.gov.sp.defensoria.grp.comum.RecursoNaoEncontradoException(
                    "Tipo de recebimento inválido.");
        };
    }

    private SituacaoRecebimentoDto situacao(Long id) {
        RecebimentoService.Situacao s = recebimentos.situacao(id);
        return new SituacaoRecebimentoDto(RecebimentoDto.de(s.provisorio()), RecebimentoDto.de(s.definitivo()),
                s.avisos());
    }

    @GetMapping("/{id:\\d+}/recebimento")
    SituacaoRecebimentoDto recebimento(@PathVariable Long id) {
        return situacao(id);
    }

    /** Registrar ou corrigir o recebimento: Gestor ou Administrador (ver SegurancaConfig). */
    @PutMapping("/{id:\\d+}/recebimento/{tipo:provisorio|definitivo}")
    SituacaoRecebimentoDto salvarRecebimento(@PathVariable Long id, @PathVariable String tipo,
                                             @RequestBody RecebimentoRequest r) {
        recebimentos.salvar(id, tipo(tipo), new RecebimentoService.Dados(r.dataComunicacao(), r.dataRecebimento(),
                r.responsaveis(), r.observacao(), r.prazoDefinitivoDias(), r.garantiaAnos(),
                Boolean.TRUE.equals(r.registrarEncerramento())));
        return situacao(id);
    }

    @DeleteMapping("/{id:\\d+}/recebimento/{tipo:provisorio|definitivo}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluirRecebimento(@PathVariable Long id, @PathVariable String tipo) {
        recebimentos.excluir(id, tipo(tipo));
    }

    @GetMapping("/{id:\\d+}/recebimento/{tipo:provisorio|definitivo}/termo")
    ResponseEntity<byte[]> termo(@PathVariable Long id, @PathVariable String tipo) {
        Contrato c = obras.contrato(obras.obra(id));
        String nome = "termo-recebimento-" + tipo + "-contrato-" + c.numeroAno().replace('/', '-') + ".docx";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(nome).build().toString())
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                .body(recebimentos.termo(id, tipo(tipo)));
    }

    // ---------- Painel ----------

    record PainelDto(Long id, String nome, String contrato, String unidadeGestoraCodigo, String contratada,
                     BigDecimal valorAtual, GrupoSituacao grupo, String situacao, LocalDate dataPrevistaTermino,
                     BigDecimal valorPlanilha, BigDecimal percentualPrevisto, BigDecimal percentualMedido,
                     BigDecimal valorMedido, LocalDate ultimaMedicao, long medicoesRascunho, LocalDate ultimoDiario,
                     LocalDate recebimentoProvisorio, LocalDate recebimentoDefinitivo, LocalDate garantiaAte,
                     int pendenciasTce, List<String> alertas) {
        static PainelDto de(PainelObrasService.Linha l) {
            var x = l.obra();
            Contrato c = x.contrato();
            return new PainelDto(x.obra().getId(), x.obra().getNome(), c.numeroAno(), c.unidadeGestoraCodigo(),
                    c.fornecedores().stream().map(Pessoa::nome).findFirst().orElse(null),
                    c.valorAtual() != null ? c.valorAtual() : c.valorOriginal(), GrupoSituacao.de(x.situacaoAtual()),
                    x.situacaoAtual() == null ? null : x.situacaoAtual().getDescricao(), l.dataPrevistaTermino(),
                    l.valorPlanilha(), l.percentualPrevisto(), l.percentualMedido(), l.valorMedido(),
                    l.ultimaMedicao(), l.medicoesRascunho(), l.ultimoDiario(), l.recebimentoProvisorio(),
                    l.recebimentoDefinitivo(), l.garantiaAte(), l.pendenciasTce(), l.alertas());
        }
    }

    @GetMapping("/painel")
    List<PainelDto> painel(@RequestParam(required = false) Long unidadeGestoraId) {
        return painel.painel(unidadeGestoraId).stream().map(PainelDto::de).toList();
    }
}
