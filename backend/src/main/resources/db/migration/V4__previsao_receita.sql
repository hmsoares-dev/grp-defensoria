-- Receita prevista: valor inicial da LOA por UG, exercício, natureza e fonte,
-- e as revisões feitas ao longo do ano. Nada é sobrescrito: cada revisão é um registro novo,
-- e o valor inicial da LOA nunca muda.

CREATE TABLE receita.previsao_receita (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    unidade_gestora_id  BIGINT        NOT NULL REFERENCES comum.unidade_gestora (id),
    exercicio           SMALLINT      NOT NULL,
    natureza_id         BIGINT        NOT NULL REFERENCES receita.natureza_receita (id),
    fonte_id            BIGINT        NOT NULL REFERENCES receita.fonte_recurso (id),
    valor_inicial       NUMERIC(15,2) NOT NULL CHECK (valor_inicial >= 0),
    ato_loa             VARCHAR(120),
    criado_em           TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por          VARCHAR(100)  NOT NULL,
    alterado_em         TIMESTAMPTZ,
    alterado_por        VARCHAR(100),
    versao              BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT uk_previsao_receita UNIQUE (unidade_gestora_id, exercicio, natureza_id, fonte_id)
);

CREATE INDEX ix_previsao_ug_exercicio ON receita.previsao_receita (unidade_gestora_id, exercicio);

-- Cada revisão guarda o valor anterior e o novo valor previsto (o total, não a diferença)
CREATE TABLE receita.revisao_previsao (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    previsao_id      BIGINT        NOT NULL REFERENCES receita.previsao_receita (id),
    numero           SMALLINT      NOT NULL CHECK (numero > 0),
    data_revisao     DATE          NOT NULL,
    valor_anterior   NUMERIC(15,2) NOT NULL CHECK (valor_anterior >= 0),
    valor_revisado   NUMERIC(15,2) NOT NULL CHECK (valor_revisado >= 0),
    ato              VARCHAR(120),
    justificativa    VARCHAR(500)  NOT NULL,
    criado_em        TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por       VARCHAR(100)  NOT NULL,
    alterado_em      TIMESTAMPTZ,
    alterado_por     VARCHAR(100),
    versao           BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT uk_revisao_numero UNIQUE (previsao_id, numero)
);
