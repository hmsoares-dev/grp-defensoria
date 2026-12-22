package br.gov.sp.defensoria.grp.licitacoes.pncp;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import br.gov.sp.defensoria.grp.licitacoes.pncp.ClientePncp.Resposta;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
class HttpClienteCompras implements ClienteCompras {

    private final String endereco;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build();

    HttpClienteCompras(@Value("${grp.compras.endereco:https://dadosabertos.compras.gov.br}") String endereco) {
        this.endereco = endereco;
    }

    @Override
    public Resposta consultar(String caminho) {
        try {
            HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create(endereco + caminho))
                            .timeout(Duration.ofSeconds(60)).header("Accept", "application/json").GET().build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            return new Resposta(r.statusCode(), r.body(), null);
        } catch (IOException e) {
            throw new RegraNegocioException("Não foi possível falar com o Compras.gov.br. Tente de novo mais tarde.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RegraNegocioException("A consulta ao Compras.gov.br foi interrompida.");
        }
    }
}
