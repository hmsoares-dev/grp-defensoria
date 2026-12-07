package br.gov.sp.defensoria.grp;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

/** Garante que os módulos (comum, receita, ...) não acessam as partes internas uns dos outros. */
class ModularidadeTest {

    @Test
    void modulosRespeitamFronteiras() {
        ApplicationModules.of(GrpApplication.class).verify();
    }
}
