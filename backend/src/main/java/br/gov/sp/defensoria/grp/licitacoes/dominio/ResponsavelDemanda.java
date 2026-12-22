package br.gov.sp.defensoria.grp.licitacoes.dominio;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/** Responsável pelo DFD: nome, cargo ou função e e-mail institucional. */
@Embeddable
public record ResponsavelDemanda(@Column(nullable = false, length = 200) String nome,
                                 @Column(length = 200) String cargo,
                                 @Column(length = 200) String email) {

    ResponsavelDemanda conferido() {
        return new ResponsavelDemanda(Textos.obrigatorio(nome, 200, "O nome do responsável"),
                Textos.opcional(cargo, 200, "O cargo do responsável"),
                Textos.opcional(email, 200, "O e-mail do responsável"));
    }

    @Override
    public String toString() {
        return nome + (cargo == null ? "" : ", " + cargo) + (email == null ? "" : " (" + email + ")");
    }
}
