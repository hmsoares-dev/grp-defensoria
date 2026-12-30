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
    TCE_TIPO_PROCESSO(Area.CONTROLE_INTERNO, "TCE-SP: tipos de processo",
            "Tipo escolhido no cadastro de cada processo do Tribunal.", false),
    TCE_RESULTADO(Area.CONTROLE_INTERNO, "TCE-SP: resultados do julgamento", "Como o Tribunal julgou o processo.", false),
    TCE_TIPO_APONTAMENTO(Area.CONTROLE_INTERNO, "TCE-SP: tipos de apontamento",
            "O que o Tribunal fez: recomendou, determinou, ressalvou...", false),
    TCE_ORIGEM(Area.CONTROLE_INTERNO, "TCE-SP: origem do apontamento", "Documento do Tribunal em que o apontamento está.", false),
    TCE_ASSUNTO(Area.CONTROLE_INTERNO, "Controle Interno: assuntos", "Área a que o apontamento ou o pedido se refere.", false),
    TCE_TIPO_PEDIDO(Area.CONTROLE_INTERNO, "Pedidos extraordinários: tipos", "O que foi pedido à Defensoria.", false),
    TCE_ORGAO(Area.CONTROLE_INTERNO, "Pedidos extraordinários: quem pede",
            "Órgão ou setor que fez o pedido.", false),
    TCE_DOCUMENTO_PRESTACAO(Area.CONTROLE_INTERNO, "Prestação de contas: documentos",
            "O que cada prestação de contas anual precisa ter. A mudança vale para as prestações iniciadas depois dela.", false),
    EQUIPAMENTO_OPERADORA(Area.EQUIPAMENTOS, "Operadoras", "Operadora da linha do celular ou do modem.", false),
    EQUIPAMENTO_ACESSORIO(Area.EQUIPAMENTOS, "Acessórios", "O que é entregue junto com o aparelho e aparece no termo.", false),
    EQUIPAMENTO_ESTADO(Area.EQUIPAMENTOS, "Estado do aparelho", "Como o aparelho está na entrega e na devolução. Aparece no termo.", false),
    LICENCA_TIPO(Area.EQUIPAMENTOS, "Tipos de licença", "Forma de contratação da licença de software.", false),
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
