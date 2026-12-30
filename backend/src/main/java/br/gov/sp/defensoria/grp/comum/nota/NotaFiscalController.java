package br.gov.sp.defensoria.grp.comum.nota;

import java.io.IOException;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Lê o XML da nota para preencher o ateste. Nada fica gravado. */
@RestController
class NotaFiscalController {

    @PostMapping(path = "/api/v1/notas-fiscais/leitura", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    NotaFiscalXml ler(@RequestPart("arquivo") MultipartFile arquivo) throws IOException {
        return LeitorNotaFiscal.ler(arquivo.getBytes());
    }
}
