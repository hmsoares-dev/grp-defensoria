package br.gov.sp.defensoria.grp.comum.copia;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Chama pg_dump e pg_restore, nesta máquina ou dentro do contêiner do banco (grp.copia.prefixo). */
@Component
class FerramentaPostgres {

    private static final long LIMITE_MINUTOS = 60;

    private final List<String> prefixo;
    private final String url;
    private final String usuario;
    private final String senha;

    FerramentaPostgres(@Value("${grp.copia.prefixo:}") List<String> prefixo, @Value("${spring.datasource.url}") String url,
            @Value("${spring.datasource.username}") String usuario, @Value("${spring.datasource.password}") String senha) {
        this.prefixo = prefixo.stream().map(String::trim).filter(p -> !p.isEmpty()).toList();
        this.url = url;
        this.usuario = usuario;
        this.senha = senha;
    }

    /** Copia o banco inteiro para o arquivo, no formato compactado do pg_dump. */
    void copiar(Path destino) throws IOException, InterruptedException {
        URI banco = URI.create(url.substring("jdbc:".length()));
        List<String> comando = new ArrayList<>(prefixo);
        comando.addAll(List.of("pg_dump", "--format=custom", "--no-password", "--username=" + usuario,
                "--dbname=" + banco.getPath().substring(1)));
        if (prefixo.isEmpty()) {
            comando.add("--host=" + banco.getHost());
            comando.add("--port=" + (banco.getPort() < 0 ? 5432 : banco.getPort()));
        }
        executar(comando, null, destino);
    }

    /** Lê a cópia do começo ao fim, como numa recuperação, sem gravar nada. Falha se estiver cortada ou corrompida. */
    void conferir(Path arquivo) throws IOException, InterruptedException {
        List<String> comando = new ArrayList<>(prefixo);
        comando.addAll(List.of("pg_restore", "--file=/dev/null"));
        executar(comando, arquivo, null);
    }

    private void executar(List<String> comando, Path entrada, Path saida) throws IOException, InterruptedException {
        Path mensagens = Files.createTempFile("grp-copia", ".log");
        try {
            ProcessBuilder pb = new ProcessBuilder(comando)
                    .redirectError(mensagens.toFile())
                    .redirectOutput(saida == null ? ProcessBuilder.Redirect.DISCARD : ProcessBuilder.Redirect.to(saida.toFile()));
            if (entrada != null) {
                pb.redirectInput(new File(entrada.toString()));
            }
            if (prefixo.isEmpty()) {
                // pelo ambiente: na linha de comando a senha apareceria na lista de processos
                pb.environment().put("PGPASSWORD", senha);
            }
            Process processo = pb.start();
            try {
                if (entrada == null) {
                    processo.getOutputStream().close();
                }
                if (!processo.waitFor(LIMITE_MINUTOS, TimeUnit.MINUTES)) {
                    throw new IOException("passou de " + LIMITE_MINUTOS + " minutos sem terminar");
                }
            } finally {
                processo.destroyForcibly();
            }
            if (processo.exitValue() != 0) {
                String texto = new String(Files.readAllBytes(mensagens), StandardCharsets.UTF_8).trim();
                throw new IOException(texto.isEmpty() ? "o programa terminou com o código " + processo.exitValue() : texto);
            }
        } finally {
            Files.deleteIfExists(mensagens);
        }
    }
}
