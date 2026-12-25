package br.gov.sp.defensoria.grp.comum.api;

import br.gov.sp.defensoria.grp.comum.ArquivoRecebido;
import java.nio.charset.StandardCharsets;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/**
 * Entrega de arquivos guardados no banco. Só PDF abre no navegador; o resto é baixado. Um arquivo antigo, de quando
 * qualquer tipo era aceito, sai como arquivo comum, que o navegador não executa.
 */
public final class ArquivoGuardado {

    private ArquivoGuardado() {
    }

    /** Abre no navegador se for PDF. */
    public static ResponseEntity<byte[]> abrir(String nome, String tipoConteudo, byte[] conteudo) {
        return responder(MediaType.APPLICATION_PDF_VALUE.equals(tipoConteudo), nome, tipoConteudo, conteudo);
    }

    public static ResponseEntity<byte[]> baixar(String nome, String tipoConteudo, byte[] conteudo) {
        return responder(false, nome, tipoConteudo, conteudo);
    }

    private static ResponseEntity<byte[]> responder(boolean noNavegador, String nome, String tipoConteudo, byte[] conteudo) {
        var destino = noNavegador ? ContentDisposition.inline() : ContentDisposition.attachment();
        return ResponseEntity.ok()
                .contentType(ArquivoRecebido.tipoAceito(tipoConteudo) ? MediaType.parseMediaType(tipoConteudo)
                        : MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION, destino.filename(nome, StandardCharsets.UTF_8).build().toString())
                .body(conteudo);
    }
}
