package br.gov.sp.defensoria.grp.orcamento.api;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.orcamento.aplicacao.ImportacaoLoaService;
import br.gov.sp.defensoria.grp.orcamento.aplicacao.ImportacaoLoaService.Importacao;
import br.gov.sp.defensoria.grp.orcamento.aplicacao.ImportacaoLoaService.Previa;
import br.gov.sp.defensoria.grp.orcamento.aplicacao.ImportacaoLoaService.ResultadoImportacao;
import br.gov.sp.defensoria.grp.orcamento.dominio.ArquivoLoa;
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

/** Arquivos guardados com a LOA e importação da despesa fixada a partir do PDF da lei. */
@RestController
@RequestMapping("/api/v1")
class ImportacaoLoaController {

    private final ImportacaoLoaService servico;

    ImportacaoLoaController(ImportacaoLoaService servico) {
        this.servico = servico;
    }

    record ArquivoDto(Long id, String titulo, String nomeArquivo, String tipoConteudo, long tamanho,
                      Instant criadoEm, String criadoPor) {
        static ArquivoDto de(ArquivoLoa a) {
            return new ArquivoDto(a.getId(), a.getTitulo(), a.getNomeArquivo(), a.getTipoConteudo(), a.getTamanho(),
                    a.getCriadoEm(), a.getCriadoPor());
        }
    }

    @GetMapping("/loas/{exercicio}/arquivos")
    List<ArquivoDto> arquivos(@PathVariable int exercicio) {
        return servico.arquivos(exercicio).stream().map(ArquivoDto::de).toList();
    }

    @PostMapping(path = "/loas/{exercicio}/arquivos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    ArquivoDto guardar(@PathVariable int exercicio, @RequestParam String titulo,
                       @RequestParam("arquivo") MultipartFile arquivo) throws IOException {
        return ArquivoDto.de(servico.guardarArquivo(exercicio, titulo, arquivo.getOriginalFilename(),
                arquivo.getContentType(), arquivo.getBytes()));
    }

    @GetMapping("/arquivos-loa/{id}/conteudo")
    ResponseEntity<byte[]> baixar(@PathVariable Long id) {
        ArquivoLoa a = servico.arquivo(id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(a.getTipoConteudo()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                        .filename(a.getNomeArquivo(), StandardCharsets.UTF_8).build().toString())
                .body(a.getConteudo());
    }

    @DeleteMapping("/arquivos-loa/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void excluir(@PathVariable Long id) {
        servico.excluirArquivo(id);
    }

    /** Lê o PDF e devolve a prévia. Nada é gravado. */
    @PostMapping(path = "/importacao-loa/leitura", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    Previa ler(@RequestParam("arquivo") MultipartFile arquivo,
               @RequestParam(defaultValue = "42001") String unidadeOrcamentaria) throws IOException {
        if (arquivo.isEmpty()) {
            throw new RegraNegocioException("Escolha o arquivo PDF da LOA.");
        }
        return servico.ler(arquivo.getBytes(), unidadeOrcamentaria);
    }

    /** Grava na LOA o que foi conferido (e corrigido) na prévia. */
    @PostMapping("/importacao-loa")
    ResultadoImportacao gravar(@RequestBody Importacao importacao) {
        return servico.gravar(importacao);
    }
}
