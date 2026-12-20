package br.gov.sp.defensoria.grp.obras.api;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.obras.aplicacao.AudespService;
import br.gov.sp.defensoria.grp.obras.aplicacao.AudespService.LinhaSemestral;
import br.gov.sp.defensoria.grp.obras.dominio.DocumentoAudesp;
import br.gov.sp.defensoria.grp.obras.api.ObraController.EnvioDto;
import br.gov.sp.defensoria.grp.obras.api.ObraController.ObraResumoDto;
import br.gov.sp.defensoria.grp.obras.api.ObraController.SituacaoDto;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Atualização semestral das obras (Audesp): todas as obras do semestre, a situação que vai no arquivo,
 * o .zip com os arquivos das obras prontas e o registro do envio.
 */
@RestController
@RequestMapping("/api/v1/obras/atualizacao-semestral")
@Transactional
class AtualizacaoSemestralController {

    private final AudespService audesp;

    AtualizacaoSemestralController(AudespService audesp) {
        this.audesp = audesp;
    }

    record LinhaDto(ObraResumoDto obra, SituacaoDto situacao, LocalDate dataSituacao, List<String> pendencias,
                    EnvioDto envio) {
        static LinhaDto de(LinhaSemestral l) {
            return new LinhaDto(ObraResumoDto.de(l.obra()), SituacaoDto.de(l.situacao()), l.dataSituacao(),
                    l.pendencias(), EnvioDto.de(l.envio()));
        }
    }

    private static String referencia(Integer ano, Integer mes) {
        if (ano == null || mes == null) {
            throw new RegraNegocioException("Informe o ano e o semestre.");
        }
        return AudespService.referenciaSemestre(ano, mes);
    }

    @GetMapping
    List<LinhaDto> listar(@RequestParam Integer ano, @RequestParam Integer mes,
                          @RequestParam(required = false) Long unidadeGestoraId) {
        return audesp.semestral(referencia(ano, mes), unidadeGestoraId).stream().map(LinhaDto::de).toList();
    }

    @GetMapping("/arquivo")
    ResponseEntity<byte[]> arquivo(@RequestParam Integer ano, @RequestParam Integer mes,
                                   @RequestParam(required = false) Long unidadeGestoraId) {
        return ObraController.baixar(audesp.zipSemestral(referencia(ano, mes), unidadeGestoraId),
                MediaType.parseMediaType("application/zip"));
    }

    record EnvioLoteRequest(Integer ano, Integer mes, List<Long> obraIds, LocalDate dataEnvio, String protocolo) {
    }

    /** Marca como enviadas as obras escolhidas (o mesmo arquivo do .zip). */
    @PostMapping("/envios")
    List<EnvioDto> registrar(@Valid @RequestBody EnvioLoteRequest r) {
        String ref = referencia(r.ano(), r.mes());
        if (r.obraIds() == null || r.obraIds().isEmpty()) {
            throw new RegraNegocioException("Escolha as obras enviadas.");
        }
        return r.obraIds().stream().map(id -> EnvioDto.de(audesp.registrarEnvio(id,
                DocumentoAudesp.ATUALIZACAO_SEMESTRAL, ref, r.protocolo(), r.dataEnvio()))).toList();
    }
}
