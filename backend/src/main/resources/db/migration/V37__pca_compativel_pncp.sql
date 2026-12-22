-- PCA e DFD com os mesmos campos do Documento de Formalização da Demanda do Compras.gov.br e do PNCP
-- (pedido de Henrique, 22/12/2026, com os DFDs 18/2026 e 40/2026 da UASG 990037 como modelo).

-- Número do DFD: sequencial no ano em que o documento é feito (40/2026), que não é o ano do PCA (2027).
-- Os que já existem mantêm o número que têm hoje.
ALTER TABLE licitacoes.demanda ADD COLUMN ano_documento SMALLINT;
UPDATE licitacoes.demanda SET ano_documento = ano;
ALTER TABLE licitacoes.demanda ALTER COLUMN ano_documento SET NOT NULL;
ALTER TABLE licitacoes.demanda DROP CONSTRAINT ux_demanda_numero;
ALTER TABLE licitacoes.demanda ADD CONSTRAINT ux_demanda_numero UNIQUE (unidade_gestora_id, ano_documento, numero);
COMMENT ON COLUMN licitacoes.demanda.ano IS 'Ano do PCA, o mesmo da data da conclusão da contratação';
COMMENT ON COLUMN licitacoes.demanda.ano_documento IS 'Ano do DFD, parte do número (18/2026)';
COMMENT ON COLUMN licitacoes.demanda.unidade_requisitante IS 'Área requisitante';
COMMENT ON COLUMN licitacoes.demanda.data_desejada IS 'Data da conclusão da contratação (dataDesejada no PNCP)';

-- Responsáveis: nenhum, um ou vários
CREATE TABLE licitacoes.demanda_responsavel (
    demanda_id  BIGINT        NOT NULL REFERENCES licitacoes.demanda (id) ON DELETE CASCADE,
    ordem       INTEGER       NOT NULL,
    nome        VARCHAR(200)  NOT NULL,
    cargo       VARCHAR(200),
    email       VARCHAR(200),
    PRIMARY KEY (demanda_id, ordem)
);
INSERT INTO licitacoes.demanda_responsavel (demanda_id, ordem, nome) SELECT id, 0, responsavel FROM licitacoes.demanda;
ALTER TABLE licitacoes.demanda DROP COLUMN responsavel;

CREATE TABLE licitacoes.demanda_acompanhamento (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    demanda_id    BIGINT         NOT NULL REFERENCES licitacoes.demanda (id) ON DELETE CASCADE,
    texto         VARCHAR(1200)  NOT NULL,
    criado_em     TIMESTAMPTZ    NOT NULL DEFAULT now(),
    criado_por    VARCHAR(100)   NOT NULL,
    alterado_em   TIMESTAMPTZ,
    alterado_por  VARCHAR(100),
    versao        BIGINT         NOT NULL DEFAULT 0
);
CREATE INDEX ix_demanda_acompanhamento ON licitacoes.demanda_acompanhamento (demanda_id);
COMMENT ON TABLE licitacoes.demanda_acompanhamento IS 'Acompanhamento do DFD: anotações das pessoas e registros automáticos (envio e análise)';

CREATE TABLE licitacoes.demanda_relacionamento (
    demanda_id      BIGINT NOT NULL REFERENCES licitacoes.demanda (id) ON DELETE CASCADE,
    relacionada_id  BIGINT NOT NULL REFERENCES licitacoes.demanda (id) ON DELETE CASCADE,
    PRIMARY KEY (demanda_id, relacionada_id),
    CHECK (demanda_id <> relacionada_id)
);
CREATE INDEX ix_demanda_relacionada ON licitacoes.demanda_relacionamento (relacionada_id);
COMMENT ON TABLE licitacoes.demanda_relacionamento IS 'Relacionamentos: vinculação ou dependência com outros DFDs';

-- Itens: classe (material) ou grupo (serviço), PDM e categoria em cada item. Descrição do item é opcional no DFD.
ALTER TABLE licitacoes.demanda_item ADD COLUMN categoria_pca INTEGER;
UPDATE licitacoes.demanda_item i SET categoria_pca = d.categoria_pca FROM licitacoes.demanda d WHERE d.id = i.demanda_id;
ALTER TABLE licitacoes.demanda_item ALTER COLUMN categoria_pca SET NOT NULL;
ALTER TABLE licitacoes.demanda DROP COLUMN categoria_pca;
ALTER TABLE licitacoes.demanda_item ADD COLUMN classificacao_superior_codigo VARCHAR(100);
ALTER TABLE licitacoes.demanda_item ADD COLUMN classificacao_superior_nome VARCHAR(255);
ALTER TABLE licitacoes.demanda_item ADD COLUMN pdm_codigo VARCHAR(100);
ALTER TABLE licitacoes.demanda_item ADD COLUMN pdm_descricao VARCHAR(255);
ALTER TABLE licitacoes.demanda_item ALTER COLUMN descricao DROP NOT NULL;
COMMENT ON COLUMN licitacoes.demanda_item.classificacao_superior_nome IS 'Classe do material (CATMAT) ou grupo do serviço (CATSER)';
-- Numeração separada: materiais 1, 2, 3... e serviços 1, 2, 3...
ALTER TABLE licitacoes.demanda_item DROP CONSTRAINT ux_demanda_item;
UPDATE licitacoes.demanda_item i SET numero = n.novo
  FROM (SELECT id, row_number() OVER (PARTITION BY demanda_id, tipo ORDER BY numero) AS novo FROM licitacoes.demanda_item) n
 WHERE n.id = i.id;
ALTER TABLE licitacoes.demanda_item ADD CONSTRAINT ux_demanda_item UNIQUE (demanda_id, tipo, numero);

-- Itens do PCA vindos das demandas levavam a categoria no lugar da classe, que o PNCP não reconhece. O que ainda
-- não foi publicado fica sem classe, e o GRP pede para completar antes de aprovar ou publicar.
ALTER TABLE licitacoes.pca_item ALTER COLUMN classificacao_superior_codigo DROP NOT NULL;
ALTER TABLE licitacoes.pca_item ALTER COLUMN classificacao_superior_nome DROP NOT NULL;
ALTER TABLE licitacoes.pca_item ALTER COLUMN descricao DROP NOT NULL;
UPDATE licitacoes.pca_item
   SET classificacao_superior_codigo = NULL, classificacao_superior_nome = NULL, catalogo = 1
 WHERE demanda_id IS NOT NULL AND pncp_situacao = 'NAO_ENVIADO' AND classificacao_superior_codigo = categoria_pca::text;
COMMENT ON COLUMN licitacoes.pca_item.grupo_contratacao_codigo IS 'Código da contratação futura (PNCP); padrão: código da unidade e número do DFD';
COMMENT ON COLUMN licitacoes.pca_item.grupo_contratacao_nome IS 'Nome da contratação futura (PNCP); padrão: descrição sucinta do objeto do DFD';

ALTER TABLE licitacoes.pca ADD COLUMN autoridade_aprovacao VARCHAR(200);
COMMENT ON COLUMN licitacoes.pca.autoridade_aprovacao IS 'Autoridade competente que aprovou o plano (nome e cargo)';

-- Classes de material (CATMAT) e grupos de serviço (CATSER) do Compras.gov.br, carregados pela tela
CREATE TABLE licitacoes.catalogo_compras (
    tipo           VARCHAR(10)   NOT NULL CHECK (tipo IN ('MATERIAL', 'SERVICO')),
    codigo         VARCHAR(20)   NOT NULL,
    nome           VARCHAR(255)  NOT NULL,
    ativo          BOOLEAN       NOT NULL DEFAULT TRUE,
    atualizado_em  TIMESTAMPTZ   NOT NULL DEFAULT now(),
    PRIMARY KEY (tipo, codigo)
);
COMMENT ON TABLE licitacoes.catalogo_compras IS 'Classes do CATMAT e grupos do CATSER (dados abertos do Compras.gov.br)';

-- UASG do Fundo de Assistência Judiciária, como está nos DFDs. O CNPJ do órgão fica para ser informado na tela.
ALTER TABLE licitacoes.unidade_pncp ALTER COLUMN cnpj_orgao DROP NOT NULL;
INSERT INTO licitacoes.unidade_pncp (unidade_gestora_id, codigo_unidade, criado_por)
SELECT u.id, '990037', 'migracao' FROM comum.unidade_gestora u
 WHERE u.codigo = '420030' AND NOT EXISTS (SELECT 1 FROM licitacoes.unidade_pncp p WHERE p.unidade_gestora_id = u.id);
