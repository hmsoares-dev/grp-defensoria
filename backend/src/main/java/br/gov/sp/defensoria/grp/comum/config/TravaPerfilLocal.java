package br.gov.sp.defensoria.grp.comum.config;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.Profiles;

/**
 * O perfil "local" desliga o login. Se ele for ativado por engano num servidor (banco em outra máquina, PNCP de
 * produção ou outro perfil junto), o GRP se recusa a subir, antes mesmo de abrir o banco.
 */
public class TravaPerfilLocal implements EnvironmentPostProcessor, Ordered {

    private static final Pattern SERVIDOR = Pattern.compile("^jdbc:postgresql://(\\[[^]]*]|[^:/?]*)(.*)$");
    private static final List<String> DESTA_MAQUINA = List.of("", "localhost", "127.0.0.1", "[::1]", "host.docker.internal");

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment ambiente, SpringApplication aplicacao) {
        if (!ambiente.acceptsProfiles(Profiles.of("local"))) {
            return;
        }
        List<String> motivos = new ArrayList<>();
        String banco = ambiente.getProperty("spring.datasource.url", "");
        Matcher m = SERVIDOR.matcher(banco);
        // Lista de servidores (a,b) também conta como banco de fora
        if (m.matches() && (!DESTA_MAQUINA.contains(m.group(1).toLowerCase()) || m.group(2).split("/", 2)[0].contains(","))) {
            motivos.add("o banco de dados está em outra máquina (GRP_DB_URL)");
        }
        if ("PRODUCAO".equalsIgnoreCase(ambiente.getProperty("grp.pncp.ambiente", ""))) {
            motivos.add("o PNCP está em produção (GRP_PNCP_AMBIENTE)");
        }
        if (ambiente.getActiveProfiles().length > 1) {
            motivos.add("há outros perfis ativos: " + String.join(", ", ambiente.getActiveProfiles()));
        }
        if (!motivos.isEmpty()) {
            throw new IllegalStateException("O GRP não sobe com o perfil \"local\", que não pede login, porque "
                    + String.join("; ", motivos) + ". Retire \"local\" de SPRING_PROFILES_ACTIVE neste servidor.");
        }
    }

    /** Depois de ler os application.yml. */
    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}
