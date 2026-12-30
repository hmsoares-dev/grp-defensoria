package br.gov.sp.defensoria.grp.comum.consulta;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Prazos curtos: quem está digitando não pode ficar esperando o site. */
@Component
class HttpClienteConsulta implements ClienteConsulta {

    private final Map<Site, String> enderecos;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();

    HttpClienteConsulta(@Value("${grp.consultas.brasil-api:https://brasilapi.com.br/api}") String brasilApi,
                        @Value("${grp.consultas.via-cep:https://viacep.com.br/ws}") String viaCep) {
        this.enderecos = Map.of(Site.BRASIL_API, brasilApi, Site.VIA_CEP, viaCep);
    }

    @Override
    public Resposta consultar(Site site, String caminho) throws IOException {
        try {
            HttpResponse<String> r = http.send(HttpRequest.newBuilder(URI.create(enderecos.get(site) + caminho))
                            .timeout(Duration.ofSeconds(8)).header("Accept", "application/json").GET().build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            return new Resposta(r.statusCode(), r.body());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Consulta interrompida", e);
        }
    }
}
