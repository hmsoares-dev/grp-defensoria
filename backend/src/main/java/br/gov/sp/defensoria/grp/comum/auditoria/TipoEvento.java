package br.gov.sp.defensoria.grp.comum.auditoria;

/** O que aconteceu com o registro, para o filtro e a leitura no Painel de Auditoria. */
public enum TipoEvento {
    INCLUSAO("Inclusão"),
    ALTERACAO("Alteração"),
    ESTORNO("Estorno"),
    EXCLUSAO_LOGICA("Exclusão lógica"),
    EXCLUSAO("Exclusão definitiva"),
    ACESSO("Mudança de perfil ou acesso"),
    /** O Administrador Geral passou por cima de uma trava do GRP. */
    LIBERACAO("Liberação do Administrador Geral");

    private final String nome;

    TipoEvento(String nome) {
        this.nome = nome;
    }

    public String nome() {
        return nome;
    }
}
