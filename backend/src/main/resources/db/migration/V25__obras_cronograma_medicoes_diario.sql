-- Módulo de Obras, etapa 4 (pedido de Henrique, 20/12/2026): gestão interna da obra.
-- O TCE-SP não pede estes dados; servem para acompanhar a execução.

-- Cronograma físico-financeiro: valor previsto de cada etapa da planilha em cada mês.
CREATE TABLE obras.cronograma (
    id      BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    obra_id BIGINT        NOT NULL REFERENCES obras.obra (id) ON DELETE CASCADE,
    etapa   VARCHAR(100)  NOT NULL,
    mes     DATE          NOT NULL CHECK (EXTRACT(DAY FROM mes) = 1),
    valor   NUMERIC(17,2) NOT NULL CHECK (valor >= 0),
    UNIQUE (obra_id, etapa, mes)
);

-- Boletim de medição: quantidades executadas no período, por item da planilha contratada.
CREATE TABLE obras.medicao (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    obra_id         BIGINT        NOT NULL REFERENCES obras.obra (id) ON DELETE CASCADE,
    numero          INTEGER       NOT NULL,
    periodo_inicio  DATE          NOT NULL,
    periodo_fim     DATE          NOT NULL,
    observacao      VARCHAR(2000),
    situacao        VARCHAR(20)   NOT NULL CHECK (situacao IN ('RASCUNHO', 'APROVADA')),
    aprovada_em     TIMESTAMPTZ,
    aprovada_por    VARCHAR(100),
    criado_em       TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por      VARCHAR(100)  NOT NULL,
    alterado_em     TIMESTAMPTZ,
    alterado_por    VARCHAR(100),
    versao          BIGINT        NOT NULL DEFAULT 0,
    CHECK (periodo_fim >= periodo_inicio),
    UNIQUE (obra_id, numero)
);

CREATE TABLE obras.medicao_item (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    medicao_id        BIGINT        NOT NULL REFERENCES obras.medicao (id) ON DELETE CASCADE,
    -- a planilha não pode ser trocada enquanto houver medição (regra no sistema); a cascata vale para excluir a obra
    item_planilha_id  BIGINT        NOT NULL REFERENCES obras.planilha_item (id) ON DELETE CASCADE,
    quantidade        NUMERIC(17,2) NOT NULL CHECK (quantidade > 0),
    UNIQUE (medicao_id, item_planilha_id)
);

-- Diário de obra: um registro por dia.
CREATE TABLE obras.diario (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    obra_id       BIGINT        NOT NULL REFERENCES obras.obra (id) ON DELETE CASCADE,
    data          DATE          NOT NULL,
    clima_manha   VARCHAR(20)   NOT NULL CHECK (clima_manha IN ('BOM', 'NUBLADO', 'CHUVA', 'IMPRATICAVEL')),
    clima_tarde   VARCHAR(20)   NOT NULL CHECK (clima_tarde IN ('BOM', 'NUBLADO', 'CHUVA', 'IMPRATICAVEL')),
    trabalhadores INTEGER       NOT NULL CHECK (trabalhadores >= 0),
    atividades    VARCHAR(4000) NOT NULL,
    ocorrencias   VARCHAR(4000),
    responsavel   VARCHAR(150),
    criado_em     TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por    VARCHAR(100)  NOT NULL,
    alterado_em   TIMESTAMPTZ,
    alterado_por  VARCHAR(100),
    versao        BIGINT        NOT NULL DEFAULT 0,
    UNIQUE (obra_id, data)
);
