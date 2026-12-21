package br.gov.sp.defensoria.grp.licitacoes.pncp;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Cliente HTTP do PNCP: login do sistema integrador (token de 1 hora, renovado antes de vencer) e chamadas. */
@Component
class HttpClientePncp implements ClientePncp {

    private static final Duration TEMPO_LIMITE = Duration.ofSeconds(60);

    private final String ambiente;
    private final String usuario;
    private final String senha;
    private final JsonMapper json;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build();

    private String token;
    private Instant validade = Instant.EPOCH;

    HttpClientePncp(@Value("${grp.pncp.ambiente:TREINAMENTO}") String ambiente,
                    @Value("${grp.pncp.usuario:}") String usuario,
                    @Value("${grp.pncp.senha:}") String senha, JsonMapper json) {
        this.ambiente = "PRODUCAO".equalsIgnoreCase(ambiente) ? "PRODUCAO" : "TREINAMENTO";
        this.usuario = usuario;
        this.senha = senha;
        this.json = json;
    }

    @Override
    public String ambiente() {
        return ambiente;
    }

    @Override
    public String enderecoBase() {
        return "PRODUCAO".equals(ambiente) ? "https://pncp.gov.br/api/pncp" : "https://treina.pncp.gov.br/api/pncp";
    }

    @Override
    public boolean configurado() {
        return usuario != null && !usuario.isBlank() && senha != null && !senha.isBlank();
    }

    private synchronized String token() {
        if (!configurado()) {
            throw new RegraNegocioException("O usuário do PNCP não está configurado no servidor do GRP "
                    + "(GRP_PNCP_USUARIO e GRP_PNCP_SENHA). Use a prévia para conferir o que seria enviado.");
        }
        if (token != null && Instant.now().isBefore(validade)) {
            return token;
        }
        String corpo = json.writeValueAsString(Map.of("login", usuario, "senha", senha));
        HttpRequest r = HttpRequest.newBuilder(URI.create(enderecoBase() + "/v1/usuarios/login")).timeout(TEMPO_LIMITE)
                .header("Content-Type", "application/json").header("Accept", "*/*")
                .POST(HttpRequest.BodyPublishers.ofString(corpo, StandardCharsets.UTF_8)).build();
        HttpResponse<String> resp = enviar(r);
        String autorizacao = resp.headers().firstValue("authorization").orElse(null);
        if (resp.statusCode() >= 300 || autorizacao == null) {
            throw new RegraNegocioException("O PNCP recusou o login do sistema integrador (HTTP " + resp.statusCode() + ").");
        }
        token = autorizacao.startsWith("Bearer ") ? autorizacao.substring(7) : autorizacao;
        validade = Instant.now().plus(Duration.ofMinutes(50));
        return token;
    }

    @Override
    public Resposta json(String metodo, String caminho, String corpo) {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(enderecoBase() + caminho)).timeout(TEMPO_LIMITE)
                .header("Authorization", "Bearer " + token()).header("Accept", "*/*");
        if (corpo != null) {
            b.header("Content-Type", "application/json");
        }
        b.method(metodo, corpo == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(corpo, StandardCharsets.UTF_8));
        return resposta(enviar(b.build()));
    }

    @Override
    public Resposta multipart(String caminho, List<Parte> partes, Map<String, String> cabecalhos) {
        String fronteira = "grp-" + UUID.randomUUID();
        ByteArrayOutputStream corpo = new ByteArrayOutputStream();
        for (Parte p : partes) {
            String cab = "--" + fronteira + "\r\nContent-Disposition: form-data; name=\"" + p.nome() + "\""
                    + (p.nomeArquivo() != null ? "; filename=\"" + p.nomeArquivo().replace("\"", "") + "\"" : "")
                    + "\r\nContent-Type: " + p.tipoConteudo() + "\r\n\r\n";
            corpo.writeBytes(cab.getBytes(StandardCharsets.UTF_8));
            corpo.writeBytes(p.conteudo());
            corpo.writeBytes("\r\n".getBytes(StandardCharsets.UTF_8));
        }
        corpo.writeBytes(("--" + fronteira + "--\r\n").getBytes(StandardCharsets.UTF_8));
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(enderecoBase() + caminho)).timeout(TEMPO_LIMITE)
                .header("Authorization", "Bearer " + token()).header("Accept", "*/*")
                .header("Content-Type", "multipart/form-data; boundary=" + fronteira)
                .POST(HttpRequest.BodyPublishers.ofByteArray(corpo.toByteArray()));
        cabecalhos.forEach(b::header);
        return resposta(enviar(b.build()));
    }

    @Override
    public Resposta consultar(String caminho) {
        HttpRequest r = HttpRequest.newBuilder(URI.create(enderecoBase() + caminho)).timeout(TEMPO_LIMITE)
                .header("Accept", "application/json").GET().build();
        return resposta(enviar(r));
    }

    private Resposta resposta(HttpResponse<String> r) {
        return new Resposta(r.statusCode(), r.body(), r.headers().firstValue("location").orElse(null));
    }

    private HttpResponse<String> enviar(HttpRequest r) {
        try {
            return http.send(r, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new RegraNegocioException("Não foi possível falar com o PNCP (" + e.getMessage() + ").");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RegraNegocioException("A comunicação com o PNCP foi interrompida.");
        }
    }
}
