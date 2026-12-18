package br.gov.sp.defensoria.grp.comum.usuario;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;

/** Informações (cartões) e atalhos que o usuário fixou na tela inicial, na ordem escolhida. */
@Entity
@Table(schema = "comum", name = "preferencia_tela_inicial")
class PreferenciaTelaInicial {

    @Id
    @Column(length = 100)
    private String login;

    @Column(nullable = false, length = 2000)
    private String cartoes = "";

    @Column(nullable = false, length = 2000)
    private String atalhos = "";

    @Column(name = "alterado_em", nullable = false)
    private Instant alteradoEm = Instant.now();

    protected PreferenciaTelaInicial() {
    }

    PreferenciaTelaInicial(String login) {
        this.login = login;
    }

    List<String> cartoes() {
        return separar(cartoes);
    }

    List<String> atalhos() {
        return separar(atalhos);
    }

    void definir(List<String> cartoes, List<String> atalhos) {
        this.cartoes = String.join(",", cartoes);
        this.atalhos = String.join(",", atalhos);
        this.alteradoEm = Instant.now();
    }

    private static List<String> separar(String texto) {
        return texto.isBlank() ? List.of() : Arrays.asList(texto.split(","));
    }
}
