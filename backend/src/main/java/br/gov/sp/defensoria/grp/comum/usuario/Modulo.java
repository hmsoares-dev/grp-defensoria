package br.gov.sp.defensoria.grp.comum.usuario;

import java.util.Set;

/**
 * Módulos do GRP e os perfis que enxergam cada um na tela inicial e no menu.
 * As permissões de cada operação continuam na SegurancaConfig.
 */
public enum Modulo {
    RECEITA("receita", "Receita", Set.of("CONSULTA", "OPERADOR", "GESTOR", "ADMINISTRADOR")),
    ORCAMENTO("orcamento", "Orçamento", Set.of("CONSULTA", "GESTOR", "ADMINISTRADOR")),
    CONTRATOS("contratos", "Contratos", Set.of("CONSULTA", "OPERADOR", "GESTOR", "ADMINISTRADOR")),
    ATAS("atas", "Atas de Registro de Preço", Set.of("CONSULTA", "OPERADOR", "GESTOR", "ADMINISTRADOR")),
    DESPESAS("despesas", "Despesa sem contrato", Set.of("CONSULTA", "OPERADOR", "GESTOR", "ADMINISTRADOR")),
    OBRAS("obras", "Obras", Set.of("CONSULTA", "OPERADOR", "GESTOR", "ADMINISTRADOR")),
    FROTA("frota", "Frota", Set.of("CONSULTA", "OPERADOR", "GESTOR", "ADMINISTRADOR")),
    TABELAS("tabelas", "Tabelas", Set.of("ADMINISTRADOR"));

    private final String chave;
    private final String nome;
    private final Set<String> perfis;

    Modulo(String chave, String nome, Set<String> perfis) {
        this.chave = chave;
        this.nome = nome;
        this.perfis = perfis;
    }

    public String chave() {
        return chave;
    }

    public String nome() {
        return nome;
    }

    public boolean acessivelPor(Set<String> perfisDoUsuario) {
        return perfisDoUsuario.stream().anyMatch(perfis::contains);
    }
}
