package br.gov.sp.defensoria.grp.comum.usuario;

import br.gov.sp.defensoria.grp.comum.regras.TemaTela;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Tema das telas que o usuário escolheu. Quem nunca escolheu não tem linha e usa o claro. */
@Entity
@Table(schema = "comum", name = "preferencia_tema")
class PreferenciaTema {

    @Id
    @Column(length = 100)
    private String login;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TemaTela tema;

    @Column(name = "alterado_em", nullable = false)
    private Instant alteradoEm;

    protected PreferenciaTema() {
    }

    PreferenciaTema(String login) {
        this.login = login;
    }

    TemaTela tema() {
        return tema;
    }

    void definir(TemaTela tema) {
        this.tema = tema;
        this.alteradoEm = Instant.now();
    }
}
