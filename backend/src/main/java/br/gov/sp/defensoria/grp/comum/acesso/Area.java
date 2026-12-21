package br.gov.sp.defensoria.grp.comum.acesso;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Módulos e tarefas do GRP a que um perfil pode ter acesso. Uma tarefa fica dentro de um módulo e
 * tem acesso próprio: é usada para operações sensíveis que antes eram só do Administrador.
 * A chave é usada pela API e pelo frontend (menu, botões); o nome aparece na tela de perfis.
 */
public enum Area {
    RECEITA("receita", "Receita", null,
            "Receitas arrecadadas, previsão da receita e previsto x realizado."),
    RECEITA_FECHAMENTO("receita.fechamento-meses", "Fechamento de meses", RECEITA,
            "Fechar e reabrir os meses da receita (previsto e arrecadado)."),
    RECEITA_EXCLUSAO("receita.exclusao", "Exclusão de lançamentos", RECEITA,
            "Excluir receita arrecadada (com motivo) e ver o histórico de exclusões."),
    ORCAMENTO("orcamento", "Orçamento", null,
            "LOA, POS e PLOA, saldo das dotações, créditos e remanejamentos."),
    ORCAMENTO_PUBLICACAO("orcamento.publicacao", "Publicar LOA e efetivar créditos", ORCAMENTO,
            "Publicar a LOA e efetivar créditos adicionais e remanejamentos (mudam as dotações)."),
    ORCAMENTO_IMPORTACAO("orcamento.importacao", "Importar LOA, POS e PLOA", ORCAMENTO,
            "Importar o PDF da LOA, POS e PLOA e a planilha da POS."),
    LICITACOES("licitacoes", "Planejamento e Licitações", null,
            "Demandas das Unidades, Plano de Contratações Anual (PCA), ETP, termo de referência, pesquisa de preços, fases das licitações e PNCP."),
    LICITACOES_DEMANDAS("licitacoes.demandas", "Registrar demandas (DFD)", LICITACOES,
            "Registrar e enviar as demandas da Unidade para o Plano de Contratações Anual."),
    LICITACOES_PCA("licitacoes.pca", "Aprovar demandas e o PCA", LICITACOES,
            "Incluir demandas no PCA, devolver ou rejeitar, e aprovar o Plano de Contratações Anual."),
    LICITACOES_PNCP("licitacoes.pncp", "Publicar no PNCP", LICITACOES,
            "Enviar o PCA, as contratações, documentos e resultados ao Portal Nacional de Contratações Públicas."),
    CONTRATOS("contratos", "Contratos", null,
            "Contratos, fornecedores, aditivos, gestores e fiscais, anexos e execução financeira."),
    CONTRATOS_DIRECAO("contratos.direcao-fiscalizacao", "Registrar ocorrências e atestar sem designação", CONTRATOS,
            "Direção do Departamento de Contratos: registrar ocorrências e atestar faturas de qualquer contrato, sem estar designado."),
    ATAS("atas", "Atas de Registro de Preço", null, "Atas, itens e pedidos."),
    DESPESAS("despesas", "Despesa sem contrato", null, "Despesas sem contrato e sua execução financeira."),
    OBRAS("obras", "Obras", null, "Obras, medições, diário, recebimento e envio ao TCE-SP (Audesp)."),
    OBRAS_REABERTURA("obras.reabertura-medicao", "Reabrir medição aprovada", OBRAS,
            "Voltar para rascunho uma medição de obra já aprovada."),
    FROTA("frota", "Frota", null, "Atestados das Unidades, veículos, revisões e reparos, painel de gastos."),
    IMOVEIS("imoveis", "Imóveis e Unidades", null,
            "Imóveis próprios, cedidos e alugados, contratos e obras de cada Unidade, vistorias, AVCB, contas e custos."),
    TABELAS("tabelas", "Tabelas", null,
            "Unidades Gestoras, naturezas, fontes, classificações e demais tabelas do sistema."),
    PERFIS("perfis", "Perfis de acesso", null, "Criar perfis e dar acesso aos usuários."),
    AUDITORIA("auditoria", "Auditoria", null,
            "Painel de Auditoria Unificada: alterações, estornos, exclusões e mudanças de perfil de todos os módulos.");

    private final String chave;
    private final String nome;
    private final Area modulo;
    private final String descricao;

    Area(String chave, String nome, Area modulo, String descricao) {
        this.chave = chave;
        this.nome = nome;
        this.modulo = modulo;
        this.descricao = descricao;
    }

    public String chave() {
        return chave;
    }

    public String nome() {
        return nome;
    }

    /** Módulo da tarefa; null quando a própria área é um módulo. */
    public Area modulo() {
        return modulo;
    }

    public String descricao() {
        return descricao;
    }

    public boolean ehModulo() {
        return modulo == null;
    }

    public static List<Area> modulos() {
        return Arrays.stream(values()).filter(Area::ehModulo).toList();
    }

    public List<Area> tarefas() {
        return Arrays.stream(values()).filter(a -> a.modulo == this).toList();
    }

    public static Optional<Area> daChave(String chave) {
        return Arrays.stream(values()).filter(a -> a.chave.equals(chave)).findFirst();
    }
}
