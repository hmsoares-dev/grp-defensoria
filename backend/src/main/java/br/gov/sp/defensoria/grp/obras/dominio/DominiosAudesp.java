package br.gov.sp.defensoria.grp.obras.dominio;

/**
 * O que o GRP deduz do código da situação da obra no Audesp. As listas de códigos e nomes (planilha "Novo Modelo da
 * Fase IV", versão 2026_v05, TCE-SP, 26/11/2026) ficam em Tabelas, Listas do sistema, com início e fim.
 */
public final class DominiosAudesp {

    private DominiosAudesp() {
    }

    public static boolean atrasada(int situacao) {
        return situacao >= 20 && situacao <= 29;
    }

    public static boolean paralisada(int situacao) {
        return situacao >= 30 && situacao <= 49;
    }

    public static boolean encerrada(int situacao) {
        return situacao >= 90;
    }
}
