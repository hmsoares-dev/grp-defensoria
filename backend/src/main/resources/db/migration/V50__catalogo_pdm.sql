-- PDMs (Padrão Descritivo de Material, CATMAT) do Compras.gov.br, para pesquisar o código ao preencher o DFD e o PCA.
-- A base vem dos dados abertos, pela tela Integração com o PNCP.
CREATE TABLE licitacoes.catalogo_pdm (
    codigo         BIGINT        PRIMARY KEY,
    nome           VARCHAR(255)  NOT NULL,
    classe_codigo  VARCHAR(20)   NOT NULL,
    classe_nome    VARCHAR(255)  NOT NULL,
    busca          VARCHAR(300)  NOT NULL,
    ativo          BOOLEAN       NOT NULL DEFAULT TRUE,
    atualizado_em  TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX ix_catalogo_pdm_classe ON licitacoes.catalogo_pdm (classe_codigo);
COMMENT ON TABLE licitacoes.catalogo_pdm IS 'PDMs do CATMAT (dados abertos do Compras.gov.br), cada um com a sua classe';
COMMENT ON COLUMN licitacoes.catalogo_pdm.busca IS 'Nome sem acentos e em minúsculas, para a pesquisa';
