package br.gov.sp.defensoria.grp.comum.nota;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.comum.regras.RegrasDoSistema;
import java.io.IOException;
import java.time.LocalDate;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Lê o XML ou o PDF da nota para preencher o ateste. Nada fica gravado. */
@RestController
class NotaFiscalController {

    private final RegrasDoSistema regras;

    NotaFiscalController(RegrasDoSistema regras) {
        this.regras = regras;
    }

    @PostMapping(path = "/api/v1/notas-fiscais/leitura", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    NotaFiscal ler(@RequestPart("arquivo") MultipartFile arquivo) throws IOException {
        byte[] conteudo = arquivo.getBytes();
        if (!LeitorNotaPdf.ePdf(conteudo)) {
            return LeitorNotaFiscal.ler(conteudo);
        }
        if (!RegraSistema.PERMITE.equals(regras.valor(RegraSistema.LEITURA_NOTA_PDF, LocalDate.now()))) {
            throw new RegraNegocioException("A leitura da nota em PDF está desligada. Use o XML ou digite os dados.");
        }
        NotaFiscal nota = LeitorNotaPdf.ler(conteudo);
        if (nota.numero() == null && nota.emissao() == null && nota.valor() == null) {
            throw new RegraNegocioException("O GRP não encontrou os dados da nota neste PDF. Ele pode ser uma imagem ou ter um "
                    + "formato que o GRP não conhece. Use o XML ou digite os dados.");
        }
        return nota;
    }
}
