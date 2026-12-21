package br.gov.sp.defensoria.grp.licitacoes.pncp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import br.gov.sp.defensoria.grp.licitacoes.pncp.ClientePncp.FalhaDeComunicacao;
import com.sun.net.httpserver.HttpServer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** Login, token vencido, novas tentativas e queda de conexão, contra um servidor HTTP de mentira. */
class HttpClientePncpTest {

    /** Status que faz o servidor cortar a conexão depois de receber o pedido. */
    private static final int CORTAR = 0;

    private final List<String> recebidas = new ArrayList<>();
    private final Deque<Integer> respostas = new ArrayDeque<>();
    private int logins;
    private HttpServer servidor;
    private HttpClientePncp cliente;

    @BeforeEach
    void ligar() throws Exception {
        servidor = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        servidor.createContext("/", t -> {
            t.getRequestBody().readAllBytes();
            if (t.getRequestURI().getPath().endsWith("/login")) {
                t.getResponseHeaders().add("Authorization", "Bearer t" + (++logins));
                t.sendResponseHeaders(200, -1);
            } else {
                recebidas.add(t.getRequestMethod() + " " + t.getRequestHeaders().getFirst("Authorization"));
                int status = respostas.isEmpty() ? 200 : respostas.poll();
                if (status != CORTAR) {
                    t.sendResponseHeaders(status, -1);
                }
            }
            t.close();
        });
        servidor.start();
        cliente = cliente(servidor.getAddress().getPort());
    }

    private static HttpClientePncp cliente(int porta) {
        return new HttpClientePncp("TREINAMENTO", "usuario", "senha", "http://127.0.0.1:" + porta, JsonMapper.builder().build());
    }

    @AfterEach
    void desligar() {
        servidor.stop(0);
    }

    @Test
    void tokenRecusadoFazNovoLoginERepeteUmaVez() {
        respostas.add(401);
        assertThat(cliente.json("POST", "/v1/x", "{}").status()).isEqualTo(200);
        assertThat(recebidas).containsExactly("POST Bearer t1", "POST Bearer t2");
        // O token novo continua valendo; e um 401 que insiste volta para quem chamou
        respostas.addAll(List.of(401, 401));
        assertThat(cliente.json("POST", "/v1/x", "{}").status()).isEqualTo(401);
        assertThat(recebidas).hasSize(4);
    }

    @Test
    void instabilidadeRepeteSoORetificar() {
        respostas.add(503);
        assertThat(cliente.json("PATCH", "/v1/x", "{}").status()).isEqualTo(200);
        assertThat(recebidas).hasSize(2);
        recebidas.clear();
        respostas.add(503);
        assertThat(cliente.json("POST", "/v1/x", "{}").status()).isEqualTo(503);
        assertThat(recebidas).hasSize(1);
    }

    @Test
    void conexaoCortadaPodeTerChegadoEServidorForaDoArNao() {
        cliente.json("POST", "/v1/x", "{}");
        respostas.add(CORTAR);
        assertThatExceptionOfType(FalhaDeComunicacao.class).isThrownBy(() -> cliente.json("POST", "/v1/x", "{}"))
                .satisfies(e -> assertThat(e.podeTerChegado()).isTrue());
        servidor.stop(0);
        HttpClientePncp semServidor = cliente(servidor.getAddress().getPort());
        assertThatExceptionOfType(FalhaDeComunicacao.class).isThrownBy(() -> semServidor.json("POST", "/v1/x", "{}"))
                .satisfies(e -> assertThat(e.podeTerChegado()).isFalse());
    }
}
