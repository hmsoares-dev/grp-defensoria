-- GRP: esquema inicial (comum + receita/classificação)

CREATE SCHEMA IF NOT EXISTS comum;
CREATE SCHEMA IF NOT EXISTS receita;

CREATE TABLE comum.unidade_gestora (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    codigo        VARCHAR(20)  NOT NULL UNIQUE,
    nome          VARCHAR(200) NOT NULL,
    ativa         BOOLEAN      NOT NULL DEFAULT TRUE,
    criado_em     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    criado_por    VARCHAR(100) NOT NULL,
    alterado_em   TIMESTAMPTZ,
    alterado_por  VARCHAR(100),
    versao        BIGINT       NOT NULL DEFAULT 0
);

CREATE TABLE receita.natureza_receita (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    codigo           VARCHAR(30)  NOT NULL UNIQUE,
    descricao        VARCHAR(300) NOT NULL,
    analitica        BOOLEAN      NOT NULL DEFAULT TRUE,
    vigencia_inicio  DATE         NOT NULL,
    vigencia_fim     DATE,
    criado_em        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    criado_por       VARCHAR(100) NOT NULL,
    alterado_em      TIMESTAMPTZ,
    alterado_por     VARCHAR(100),
    versao           BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT ck_natureza_vigencia CHECK (vigencia_fim IS NULL OR vigencia_fim >= vigencia_inicio)
);

CREATE TABLE receita.fonte_recurso (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    codigo        VARCHAR(30)  NOT NULL UNIQUE,
    descricao     VARCHAR(300) NOT NULL,
    ativa         BOOLEAN      NOT NULL DEFAULT TRUE,
    criado_em     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    criado_por    VARCHAR(100) NOT NULL,
    alterado_em   TIMESTAMPTZ,
    alterado_por  VARCHAR(100),
    versao        BIGINT       NOT NULL DEFAULT 0
);

-- Combinações válidas de natureza + fonte por UG e exercício (preenchidas pelo Administrador)
CREATE TABLE receita.natureza_fonte (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    natureza_id         BIGINT       NOT NULL REFERENCES receita.natureza_receita (id),
    fonte_id            BIGINT       NOT NULL REFERENCES receita.fonte_recurso (id),
    unidade_gestora_id  BIGINT       NOT NULL REFERENCES comum.unidade_gestora (id),
    exercicio           SMALLINT     NOT NULL,
    criado_em           TIMESTAMPTZ  NOT NULL DEFAULT now(),
    criado_por          VARCHAR(100) NOT NULL,
    alterado_em         TIMESTAMPTZ,
    alterado_por        VARCHAR(100),
    versao              BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT uk_natureza_fonte UNIQUE (natureza_id, fonte_id, unidade_gestora_id, exercicio)
);
