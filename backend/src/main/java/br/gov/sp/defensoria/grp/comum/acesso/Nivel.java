package br.gov.sp.defensoria.grp.comum.acesso;

/** Os três níveis de acesso que um perfil pode ter em cada módulo ou tarefa (sem nível = sem acesso). */
public enum Nivel {
    CONSULTA("Apenas consulta"),
    EDICAO("Consulta, inclusão e alteração"),
    COMPLETO("Acesso completo");

    private final String nome;

    Nivel(String nome) {
        this.nome = nome;
    }

    public String nome() {
        return nome;
    }

    /** Se este nível cobre o exigido (o completo cobre a edição, que cobre a consulta). */
    public boolean cobre(Nivel exigido) {
        return compareTo(exigido) >= 0;
    }

    public static Nivel maior(Nivel a, Nivel b) {
        if (a == null) {
            return b;
        }
        return b == null || a.cobre(b) ? a : b;
    }
}
