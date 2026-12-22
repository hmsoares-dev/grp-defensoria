package br.gov.sp.defensoria.grp.licitacoes.dominio;

/** Listas fixas do módulo (os códigos do PNCP ficam na tabela dominio_pncp). */
public final class Enums {

    private Enums() {
    }

    /** Classificação do catálogo no PNCP: 1 = material, 2 = serviço. */
    public enum TipoItem {
        MATERIAL(1, "M"), SERVICO(2, "S");

        private final int codigoPncp;
        private final String letra;

        TipoItem(int codigoPncp, String letra) {
            this.codigoPncp = codigoPncp;
            this.letra = letra;
        }

        public int codigoPncp() {
            return codigoPncp;
        }

        /** Categoria do item do PCA mais comum para o tipo (1 = Material, 2 = Serviço). */
        public int categoriaPadrao() {
            return codigoPncp;
        }

        public String letra() {
            return letra;
        }
    }

    public enum Prioridade { ALTA, MEDIA, BAIXA }

    public enum SituacaoDemanda { RASCUNHO, ENVIADA, DEVOLVIDA, INCLUIDA_PCA, REJEITADA }

    public enum SituacaoPca { ELABORACAO, APROVADO, PUBLICADO }

    /** Situação do item do PCA em relação ao PNCP. */
    public enum SituacaoPncpItem { NAO_ENVIADO, ENVIADO, ALTERADO, EXCLUIDO }

    public enum Forma { LICITACAO, DISPENSA, INEXIGIBILIDADE }

    /** Situação do processo; o código PNCP da "situação da contratação" sai daqui. */
    public enum SituacaoProcesso {
        EM_ANDAMENTO(1), SUSPENSA(4), HOMOLOGADA(1), DESERTA(1), FRACASSADA(1), REVOGADA(2), ANULADA(3);

        private final int codigoPncp;

        SituacaoProcesso(int codigoPncp) {
            this.codigoPncp = codigoPncp;
        }

        public int codigoPncp() {
            return codigoPncp;
        }

        public boolean encerrada() {
            return this != EM_ANDAMENTO && this != SUSPENSA;
        }
    }

    /** Situação do item da contratação; código PNCP da "situação do item da contratação". */
    public enum SituacaoItem {
        EM_ANDAMENTO(1), HOMOLOGADO(2), CANCELADO(3), DESERTO(4), FRACASSADO(5);

        private final int codigoPncp;

        SituacaoItem(int codigoPncp) {
            this.codigoPncp = codigoPncp;
        }

        public int codigoPncp() {
            return codigoPncp;
        }
    }

    /** Como o preço de referência sai das cotações válidas (IN SEGES 65/2021, art. 6º). */
    public enum MetodoCalculo { MEDIA, MEDIANA, MENOR }

    /** Parâmetros da pesquisa de preços (IN SEGES 65/2021, art. 5º, I a V). */
    public enum FonteCotacao {
        PAINEL_PRECOS(12), CONTRATACAO_SIMILAR(12), MIDIA_ESPECIALIZADA(6), FORNECEDOR(6), NOTA_FISCAL(12);

        /** Idade máxima da cotação, em meses, antes de gerar aviso. */
        private final int mesesValidade;

        FonteCotacao(int mesesValidade) {
            this.mesesValidade = mesesValidade;
        }

        public int mesesValidade() {
            return mesesValidade;
        }
    }

    public enum TipoDocumento { ETP, TR }

    public enum SituacaoDocumento { RASCUNHO, CONCLUIDO, DISPENSADO }

    public enum ConclusaoParecer { FAVORAVEL, FAVORAVEL_COM_RESSALVAS, DESFAVORAVEL }
}
