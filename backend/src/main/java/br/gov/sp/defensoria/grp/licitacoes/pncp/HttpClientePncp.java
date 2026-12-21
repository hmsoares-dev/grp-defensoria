package br.gov.sp.defensoria.grp.licitacoes.pncp;

import br.gov.sp.defensoria.grp.comum.RegraNegocioException;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** Cliente HTTP do PNCP: login do sistema integrador (token de 1 hora, renovado antes de vencer) e chamadas. */
@Component
class HttpClientePncp implements ClientePncp {

    private static final Duration TEMPO_LIMITE = Duration.ofSeconds(60);
    private static final List<Duration> ESPERAS = List.of(Duration.ofSeconds(1), Duration.ofSeconds(3));
    private static final Set<Integer> INSTAVEL = Set.of(502, 503, 504);

    private final String ambiente;
    private final String usuario;
    private final String senha;
    /** Só para teste: troca o endereço oficial do ambiente. */
    private final String endereco;
    private final JsonMapper json;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build();

    private String token;
    private Instant validade = Instant.EPOCH;

    HttpClientePncp(@Value("${grp.pncp.ambiente:TREINAMENTO}") String ambiente,
                    @Value("${grp.pncp.usuario:}") String usuario,
                    @Value("${grp.pncp.senha:}") String senha,
                    @Value("${grp.pncp.endereco:}") String endereco, JsonMapper json) {
        this.ambiente = "PRODUCAO".equalsIgnoreCase(ambiente) ? "PRODUCAO" : "TREINAMENTO";
        this.usuario = usuario;
        this.senha = senha;
        this.endereco = endereco;
        this.json = json;
    }

    @Override
    public String ambiente() {
        return ambiente;
    }

    @Override
    public String enderecoBase() {
        if (!endereco.isBlank()) {
            return endereco;
        }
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
        HttpResponse<String> resp;
        try {
            resp = enviar(r, true);
        } catch (FalhaDeComunicacao e) {
            // Só o login falhou: a operação que viria depois não saiu do GRP
            throw new FalhaDeComunicacao(e.getMessage(), false);
        }
        String autorizacao = resp.headers().firstValue("authorization").orElse(null);
        if (resp.statusCode() >= 300 || autorizacao == null) {
            throw new RegraNegocioException("O PNCP recusou o login do sistema integrador (HTTP " + resp.statusCode() + ").");
        }
        token = autorizacao.startsWith("Bearer ") ? autorizacao.substring(7) : autorizacao;
        validade = Instant.now().plus(Duration.ofMinutes(50));
        return token;
    }

    private synchronized void descartar(String recusado) {
        if (recusado.equals(token)) {
            token = null;
        }
    }

    /**
     * Chamada com o token do login. Se o PNCP disser que o token não vale mais (401), entra de novo e repete
     * uma vez: com 401 nada foi processado.
     */
    private Resposta autenticada(HttpRequest.Builder b, boolean podeRepetir) {
        String t = token();
        HttpResponse<String> r = enviar(b.setHeader("Authorization", "Bearer " + t).build(), podeRepetir);
        if (r.statusCode() == 401) {
            descartar(t);
            r = enviar(b.setHeader("Authorization", "Bearer " + token()).build(), podeRepetir);
        }
        return resposta(r);
    }

    @Override
    public Resposta json(String metodo, String caminho, String corpo) {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(enderecoBase() + caminho)).timeout(TEMPO_LIMITE)
                .header("Accept", "*/*");
        if (corpo != null) {
            b.header("Content-Type", "application/json");
        }
        b.method(metodo, corpo == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(corpo, StandardCharsets.UTF_8));
        // Retificar (PATCH) duas vezes dá no mesmo; incluir e excluir, não
        return autenticada(b, "PATCH".equals(metodo));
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
                .header("Accept", "*/*")
                .header("Content-Type", "multipart/form-data; boundary=" + fronteira)
                .POST(HttpRequest.BodyPublishers.ofByteArray(corpo.toByteArray()));
        cabecalhos.forEach(b::header);
        return autenticada(b, false);
    }

    @Override
    public Resposta consultar(String caminho) {
        HttpRequest r = HttpRequest.newBuilder(URI.create(enderecoBase() + caminho)).timeout(TEMPO_LIMITE)
                .header("Accept", "application/json").GET().build();
        return resposta(enviar(r, true));
    }

    private Resposta resposta(HttpResponse<String> r) {
        return new Resposta(r.statusCode(), r.body(), r.headers().firstValue("location").orElse(null));
    }

    /**
     * Envia e, quando repetir é seguro, tenta de novo nas instabilidades passageiras do portal (502, 503, 504
     * ou queda da conexão), esperando um pouco mais a cada vez.
     */
    private HttpResponse<String> enviar(HttpRequest r, boolean podeRepetir) {
        int tentativas = podeRepetir ? ESPERAS.size() + 1 : 1;
        for (int i = 1; ; i++) {
            boolean ultima = i == tentativas;
            try {
                HttpResponse<String> resp = http.send(r, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (ultima || !INSTAVEL.contains(resp.statusCode())) {
                    return resp;
                }
            } catch (IOException e) {
                if (ultima) {
                    boolean naoConectou = e instanceof ConnectException || e instanceof HttpConnectTimeoutException;
                    throw new FalhaDeComunicacao("Não foi possível falar com o PNCP ("
                            + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()) + ").", !naoConectou);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new FalhaDeComunicacao("A comunicação com o PNCP foi interrompida.", true);
            }
            try {
                Thread.sleep(ESPERAS.get(i - 1));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new FalhaDeComunicacao("A comunicação com o PNCP foi interrompida.", true);
            }
        }
    }
}
