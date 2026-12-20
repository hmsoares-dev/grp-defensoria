-- Módulo de Obras, etapa 3 (pedido de Henrique, 20/12/2026): planilha orçamentária contratada (FARO do TCE-SP)
-- e termo aditivo (documento "Termo de Contrato" da Nova Fase IV do Audesp).

-- Planilha orçamentária contratada, nas 13 colunas do leiaute do FARO (V4).
CREATE TABLE obras.planilha_item (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    obra_id         BIGINT         NOT NULL REFERENCES obras.obra (id) ON DELETE CASCADE,
    ordem           INTEGER        NOT NULL,
    fonte           VARCHAR(20)    NOT NULL,
    data_base       VARCHAR(7)     NOT NULL CHECK (data_base ~ '^[0-9]{4}/(0[1-9]|1[0-2])$'),
    etapa           VARCHAR(100)   NOT NULL,
    subetapa        VARCHAR(100)   NOT NULL,
    codigo          VARCHAR(20)    NOT NULL,
    descricao       VARCHAR(1000)  NOT NULL,
    unidade         VARCHAR(20)    NOT NULL,
    quantidade      NUMERIC(17,2)  NOT NULL,
    custo_unitario  NUMERIC(17,2)  NOT NULL,
    custo_total     NUMERIC(17,2)  NOT NULL,
    bdi             NUMERIC(7,2)   NOT NULL,
    preco_unitario  NUMERIC(17,2)  NOT NULL,
    preco_total     NUMERIC(17,2)  NOT NULL,
    UNIQUE (obra_id, ordem)
);

ALTER TABLE obras.obra
    ADD COLUMN planilha_arquivo      VARCHAR(255),
    ADD COLUMN planilha_importada_em TIMESTAMPTZ,
    ADD COLUMN planilha_importada_por VARCHAR(100);

-- Dados do termo aditivo que o Audesp pede e que não ficam no cadastro do aditivo (módulo Contratos).
CREATE TABLE obras.termo_aditivo (
    id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    obra_id                BIGINT        NOT NULL REFERENCES obras.obra (id) ON DELETE CASCADE,
    aditivo_id             BIGINT        NOT NULL UNIQUE,
    codigo_termo_audesp    VARCHAR(30),
    numero_termo           VARCHAR(50),
    altera_fornecedor      BOOLEAN       NOT NULL DEFAULT FALSE,
    altera_valor_unitario  BOOLEAN       NOT NULL DEFAULT FALSE,
    fundamento_legal       VARCHAR(500),
    criado_em              TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por             VARCHAR(100)  NOT NULL,
    alterado_em            TIMESTAMPTZ,
    alterado_por           VARCHAR(100),
    versao                 BIGINT        NOT NULL DEFAULT 0
);

ALTER TABLE obras.envio_audesp DROP CONSTRAINT envio_audesp_documento_check;
ALTER TABLE obras.envio_audesp ADD CONSTRAINT envio_audesp_documento_check
    CHECK (documento IN ('AJUSTE', 'DADOS_ADICIONAIS', 'ATUALIZACAO_SEMESTRAL', 'EMPENHO', 'TERMO_ADITIVO', 'FARO'));
