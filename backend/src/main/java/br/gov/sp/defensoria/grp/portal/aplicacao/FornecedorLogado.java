package br.gov.sp.defensoria.grp.portal.aplicacao;

import java.security.Principal;

/** Quem está usando o portal. O nome é o que fica gravado como autor nos registros e na auditoria. */
public record FornecedorLogado(Long acessoId, Long fornecedorId, String pessoa, String email, String documento,
                               String fornecedor) implements Principal {

    @Override
    public String getName() {
        return "portal:" + email;
    }
}
