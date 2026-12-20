package br.gov.sp.defensoria.grp.orcamento.api;

import br.gov.sp.defensoria.grp.orcamento.aplicacao.ImportacaoPropostaService;
import br.gov.sp.defensoria.grp.orcamento.aplicacao.ImportacaoPropostaService.Importacao;
import br.gov.sp.defensoria.grp.orcamento.aplicacao.ImportacaoPropostaService.Previa;
import br.gov.sp.defensoria.grp.orcamento.aplicacao.ImportacaoPropostaService.Resultado;
import br.gov.sp.defensoria.grp.orcamento.aplicacao.LeitorPlanilhaProposta;
import br.gov.sp.defensoria.grp.orcamento.dominio.ArquivoProposta;
import br.gov.sp.defensoria.grp.orcamento.dominio.EtapaProposta;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Arquivos guardados com a POS e a PLOA e importação dos valores pelo PDF (POS e PLOA) ou planilha (POS). */
@RestController
@RequestMapping("/api/v1")
class ImportacaoPropostaController {

    private final ImportacaoPropostaService servico;

    ImportacaoPropostaController(ImportacaoPropostaService servico) {
        this.servico = servico;
    }

    record ArquivoDto(Long id, String titulo, String nomeArquivo, String tipoConteudo, long tamanho,
                      Instant criadoEm, String criadoPor) {
        static ArquivoDto de(ArquivoProposta a) {
            return new ArquivoDto(a.getId(), a.getTitulo(), a.getNomeArquivo(), a.getTipoConteudo(), a.getTamanho(),
                    a.getCriadoEm(), a.getCriadoPor());
        }
    }

    @GetMapping("/propostas-orcamentarias/{exercicio}/{etapa}/arquivos")
    List<ArquivoDto> arquivos(@PathVariable int exercicio, @PathVariable String etapa) {
        return servico.arquivos(exercicio, EtapaProposta.daUrl(etapa)).stream().map(ArquivoDto::de).toList();
    }

    @PostMapping(path = "/propostas-orcamentarias/{exercicio}/{etapa}/arquivos",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    ArquivoDto guardar(@PathVariable int exercicio, @PathVariable String etapa, @RequestParam String titulo,
                       @RequestParam("arquivo") MultipartFile arquivo) throws IOException {
        return ArquivoDto.de(servico.guardarArquivo(exercicio, EtapaProposta.daUrl(etapa), titulo,
                arquivo.getOriginalFilename(), arquivo.getContentType(), arquivo.getBytes()));
    }

    @GetMapping("/arquivos-propostas/{id}/conteudo")
    ResponseEntity<byte[]> baixar(@PathVariable Long id) {
        ArquivoProposta a = servico.arquivo(id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(a.getTipoConteudo()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                        .filename(a.getNomeArquivo(), StandardCharsets.UTF_8).build().toString())
                .body(a.getConteudo());
    }

    @DeleteMapping("/arquivos-propostas/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluir(@PathVariable Long id) {
        servico.excluirArquivo(id);
    }

    /** Lê o PDF (POS ou PLOA) ou a planilha (POS) e devolve a prévia. Nada é gravado. */
    @PostMapping(path = "/importacao-propostas/{etapa}/leitura", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    Previa ler(@PathVariable String etapa, @RequestParam("arquivo") MultipartFile arquivo,
               @RequestParam(defaultValue = "42001") String unidadeOrcamentaria) throws IOException {
        return servico.ler(EtapaProposta.daUrl(etapa), arquivo.getBytes(), arquivo.getOriginalFilename(),
                unidadeOrcamentaria);
    }

    /** Grava os valores conferidos (e corrigidos) na prévia. */
    @PostMapping("/importacao-propostas/{etapa}")
    Resultado gravar(@PathVariable String etapa, @RequestBody Importacao importacao) {
        return servico.gravar(EtapaProposta.daUrl(etapa), importacao);
    }

    /** Planilha modelo da POS. */
    @GetMapping("/importacao-propostas/modelo-planilha")
    ResponseEntity<byte[]> modelo() {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename("modelo-pos.xlsx").build().toString())
                .body(LeitorPlanilhaProposta.modelo());
    }
}
