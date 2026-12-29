package br.gov.sp.defensoria.grp.comum.regras;

import br.gov.sp.defensoria.grp.comum.acesso.Area;

/**
 * Listas para escolher que o Administrador mantém em Tabelas, com início e fim de cada item ({@link ItemLista}).
 * As do Audesp usam o código que o TCE-SP publica; nas outras o GRP cria o código a partir do nome.
 */
public enum ListaSistema {

    TIPO_UNIDADE(Area.UNIDADES, "Tipos de Unidade",
            "Tipo escolhido no cadastro de cada Unidade da Defensoria. As Regionais não têm tipo.", false),
    DOCUMENTO_PORTAL(Area.PORTAL, "Tipos de documento do portal",
            "Documentos que o fornecedor junta pelo portal, à parte da nota fiscal. Quais deles cada contrato pede se define em Portal do fornecedor, Documentos por contrato.", false),
    DOCUMENTO_PAGAMENTO(Area.CONTRATOS, "Tipos de documento de pagamento",
            "Usados no ateste da fatura e no pagamento, em contratos e em despesas sem contrato.", false),
    AUDESP_CATEGORIA(Area.OBRAS, "TCE-SP: categoria do processo", "Categoria da obra no arquivo do Ajuste.", true),
    AUDESP_TIPO_OBJETO(Area.OBRAS, "TCE-SP: tipo de objeto do contrato", "Objeto do contrato no arquivo do Ajuste.", true),
    AUDESP_TIPO_CONTRATO(Area.OBRAS, "TCE-SP: tipo de contrato", "Tipo de contrato no arquivo do Ajuste.", true),
    AUDESP_REGIME_EXECUCAO(Area.OBRAS, "TCE-SP: regime de execução", "Regime de execução nos dados adicionais da obra.", true),
    AUDESP_AREA_ATUACAO(Area.OBRAS, "TCE-SP: área de atuação", "Área de atuação nos dados adicionais da obra.", true),
    AUDESP_TIPO_OBRA_SERVICO(Area.OBRAS, "TCE-SP: tipo de obra ou serviço de engenharia",
            "Códigos até 199 aparecem para obras; de 200 em diante, para serviços de engenharia.", true),
    AUDESP_SITUACAO_OBRA(Area.OBRAS, "TCE-SP: situação da obra",
            "O código diz o grupo: 10 a 19 em execução, 20 a 29 atrasada, 30 a 49 paralisada, 90 a 99 encerrada.", true),
    AUDESP_FONTE_RECURSO(Area.OBRAS, "TCE-SP: fonte de recursos", "Fonte de recursos nos arquivos do Ajuste e do Empenho.", true);

    private final Area modulo;
    private final String nome;
    private final String descricao;
    private final boolean numerica;

    ListaSistema(Area modulo, String nome, String descricao, boolean numerica) {
        this.modulo = modulo;
        this.nome = nome;
        this.descricao = descricao;
        this.numerica = numerica;
    }

    public String modulo() { return modulo.nome(); }
    public String nome() { return nome; }
    public String descricao() { return descricao; }

    /** O código é um número publicado pelo TCE-SP, que a pessoa informa. */
    public boolean numerica() { return numerica; }

    /** Se o GRP sabe tratar este código. */
    boolean aceita(int codigo) {
        return codigo >= 1 && codigo <= 9999
                && (this != AUDESP_SITUACAO_OBRA || codigo >= 10 && codigo <= 49 || codigo >= 90 && codigo <= 99);
    }
}
