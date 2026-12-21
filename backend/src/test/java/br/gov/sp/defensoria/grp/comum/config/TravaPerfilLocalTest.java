package br.gov.sp.defensoria.grp.comum.config;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.SpringApplication;
import org.springframework.mock.env.MockEnvironment;

/** O perfil sem login só sobe no computador de quem desenvolve. */
class TravaPerfilLocalTest {

    private static void subir(MockEnvironment ambiente) {
        new TravaPerfilLocal().postProcessEnvironment(ambiente, new SpringApplication());
    }

    private static MockEnvironment ambiente(String banco, String... perfis) {
        MockEnvironment a = new MockEnvironment().withProperty("spring.datasource.url", banco);
        a.setActiveProfiles(perfis);
        return a;
    }

    @ParameterizedTest
    @ValueSource(strings = {"jdbc:postgresql://localhost:5432/grp", "jdbc:postgresql://127.0.0.1/grp", "jdbc:postgresql://[::1]:5432/grp"})
    void sobeComOBancoDestaMaquina(String banco) {
        assertThatCode(() -> subir(ambiente(banco, "local"))).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"jdbc:postgresql://grp.abc.sa-east-1.rds.amazonaws.com:5432/grp", "jdbc:postgresql://10.0.0.5/grp",
            "jdbc:postgresql://localhost:5432,10.0.0.5:5432/grp"})
    void naoSobeComOBancoDeOutraMaquina(String banco) {
        assertThatIllegalStateException().isThrownBy(() -> subir(ambiente(banco, "local"))).withMessageContaining("outra máquina");
        assertThatCode(() -> subir(ambiente(banco))).doesNotThrowAnyException();
    }

    @Test
    void naoSobeComPncpDeProducaoNemComOutroPerfil() {
        String banco = "jdbc:postgresql://localhost:5432/grp";
        assertThatIllegalStateException().isThrownBy(
                () -> subir(ambiente(banco, "local").withProperty("grp.pncp.ambiente", "PRODUCAO"))).withMessageContaining("PNCP");
        assertThatIllegalStateException().isThrownBy(() -> subir(ambiente(banco, "local", "prod"))).withMessageContaining("prod");
    }
}
