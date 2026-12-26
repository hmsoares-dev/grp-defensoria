package br.gov.sp.defensoria.grp.licitacoes.dominio;

import br.gov.sp.defensoria.grp.comum.regras.RegraSistema;
import br.gov.sp.defensoria.grp.licitacoes.dominio.Enums.TipoDocumento;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;

/**
 * Seções do Estudo Técnico Preliminar (art. 18, §1º, I a XIII, da Lei 14.133/2021; obrigatórias as do §2º:
 * I, IV, VI, VIII e XIII) e do Termo de Referência (art. 6º, XXIII, alíneas "a" a "j", todas obrigatórias). O Administrador pode exigir
 * também as outras do ETP (Tabelas, Regras do sistema).
 */
public enum SecaoDocumento {
    ETP_NECESSIDADE(TipoDocumento.ETP, "I", "Descrição da necessidade da contratação", true,
            "O problema a ser resolvido, sob a perspectiva do interesse público."),
    ETP_PREVISAO_PCA(TipoDocumento.ETP, "II", "Previsão no Plano de Contratações Anual", false,
            "Demonstração do alinhamento entre a contratação e o planejamento da Defensoria."),
    ETP_REQUISITOS(TipoDocumento.ETP, "III", "Requisitos da contratação", false, null),
    ETP_QUANTIDADES(TipoDocumento.ETP, "IV", "Estimativas das quantidades", true,
            "Acompanhadas das memórias de cálculo e dos documentos que lhes dão suporte."),
    ETP_MERCADO(TipoDocumento.ETP, "V", "Levantamento de mercado", false,
            "Análise das alternativas possíveis e justificativa técnica e econômica da escolha."),
    ETP_VALOR(TipoDocumento.ETP, "VI", "Estimativa do valor da contratação", true,
            "Com os preços unitários referenciais e as memórias de cálculo (pode ser sigilosa até a licitação)."),
    ETP_SOLUCAO(TipoDocumento.ETP, "VII", "Descrição da solução como um todo", false,
            "Inclusive exigências de manutenção e assistência técnica, quando for o caso."),
    ETP_PARCELAMENTO(TipoDocumento.ETP, "VIII", "Justificativas para o parcelamento ou não", true, null),
    ETP_RESULTADOS(TipoDocumento.ETP, "IX", "Resultados pretendidos", false,
            "Em termos de economicidade e de melhor aproveitamento dos recursos."),
    ETP_PROVIDENCIAS(TipoDocumento.ETP, "X", "Providências prévias ao contrato", false,
            "Inclusive capacitação de servidores para fiscalização e gestão contratual."),
    ETP_CORRELATAS(TipoDocumento.ETP, "XI", "Contratações correlatas e/ou interdependentes", false, null),
    ETP_IMPACTOS(TipoDocumento.ETP, "XII", "Possíveis impactos ambientais e medidas mitigadoras", false,
            "Inclusive baixo consumo de energia e logística reversa, quando for o caso."),
    ETP_VIABILIDADE(TipoDocumento.ETP, "XIII", "Posicionamento conclusivo sobre a viabilidade", true,
            "Se a contratação é razoável e adequada para atender à necessidade."),

    TR_OBJETO(TipoDocumento.TR, "a", "Definição do objeto", true,
            "Natureza, quantitativos, prazo do contrato e, se for o caso, possibilidade de prorrogação."),
    TR_FUNDAMENTACAO(TipoDocumento.TR, "b", "Fundamentação da contratação", true,
            "Referência aos estudos técnicos preliminares ou, se não forem divulgados, o extrato das partes que não sejam sigilosas."),
    TR_SOLUCAO(TipoDocumento.TR, "c", "Descrição da solução como um todo", true,
            "Considerado todo o ciclo de vida do objeto."),
    TR_REQUISITOS(TipoDocumento.TR, "d", "Requisitos da contratação", true, null),
    TR_EXECUCAO(TipoDocumento.TR, "e", "Modelo de execução do objeto", true,
            "Como o contrato deverá produzir os resultados pretendidos, do início ao fim."),
    TR_GESTAO(TipoDocumento.TR, "f", "Modelo de gestão do contrato", true,
            "Como a execução será acompanhada e fiscalizada."),
    TR_MEDICAO(TipoDocumento.TR, "g", "Critérios de medição e de pagamento", true, null),
    TR_SELECAO(TipoDocumento.TR, "h", "Forma e critérios de seleção do fornecedor", true, null),
    TR_VALOR(TipoDocumento.TR, "i", "Estimativas do valor da contratação", true,
            "Com os preços unitários referenciais, as memórias de cálculo e os documentos de suporte."),
    TR_ORCAMENTO(TipoDocumento.TR, "j", "Adequação orçamentária", true, null);

    private final TipoDocumento tipo;
    private final String inciso;
    private final String titulo;
    private final boolean obrigatoria;
    private final String ajuda;

    SecaoDocumento(TipoDocumento tipo, String inciso, String titulo, boolean obrigatoria, String ajuda) {
        this.tipo = tipo;
        this.inciso = inciso;
        this.titulo = titulo;
        this.obrigatoria = obrigatoria;
        this.ajuda = ajuda;
    }

    public static List<SecaoDocumento> de(TipoDocumento tipo) {
        return Arrays.stream(values()).filter(s -> s.tipo == tipo).toList();
    }

    public TipoDocumento tipo() {
        return tipo;
    }

    public String inciso() {
        return inciso;
    }

    public String titulo() {
        return titulo;
    }

    /** As que a lei exige valem sempre; as outras do ETP, conforme a regra do Administrador (Tabelas). */
    public boolean obrigatoria(Function<RegraSistema, String> regras) {
        return obrigatoria || RegraSistema.OBRIGATORIO.equals(regras.apply(RegraSistema.valueOf("LICITACAO_SECAO_" + name())));
    }

    public String ajuda() {
        return ajuda;
    }
}
