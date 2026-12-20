-- Módulo de Obras, etapa 5 (pedido de Henrique, 20/12/2026): recebimento provisório e definitivo da obra
-- (Lei 14.133/2021, art. 140). Prazos vêm do contrato ou do regulamento; o GRP só avisa.
CREATE TABLE obras.recebimento (
    id                      BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    obra_id                 BIGINT        NOT NULL REFERENCES obras.obra (id) ON DELETE CASCADE,
    tipo                    VARCHAR(20)   NOT NULL CHECK (tipo IN ('PROVISORIO', 'DEFINITIVO')),
    -- provisório: data em que a contratada comunicou o término
    data_comunicacao        DATE,
    data_recebimento        DATE          NOT NULL,
    responsaveis            VARCHAR(500)  NOT NULL,
    observacao              VARCHAR(4000),
    -- provisório: prazo (dias) para o definitivo, como diz o contrato
    prazo_definitivo_dias   INTEGER       CHECK (prazo_definitivo_dias > 0),
    -- definitivo: garantia de solidez e segurança (mínimo de 5 anos, art. 140, § 6º)
    garantia_anos           INTEGER       CHECK (garantia_anos >= 5),
    criado_em               TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por              VARCHAR(100)  NOT NULL,
    alterado_em             TIMESTAMPTZ,
    alterado_por            VARCHAR(100),
    versao                  BIGINT        NOT NULL DEFAULT 0,
    UNIQUE (obra_id, tipo)
);
