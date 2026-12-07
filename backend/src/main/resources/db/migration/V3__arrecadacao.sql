-- Lançamentos de receita arrecadada (um registro por crédito/documento)

-- As naturezas vieram do sistema atual, que as usa desde 2006: vigência retroativa
UPDATE receita.natureza_receita SET vigencia_inicio = DATE '2006-01-01' WHERE criado_por = 'carga-inicial';

CREATE TABLE receita.arrecadacao (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    unidade_gestora_id  BIGINT        NOT NULL REFERENCES comum.unidade_gestora (id),
    exercicio           SMALLINT      NOT NULL,
    competencia         SMALLINT      NOT NULL CHECK (competencia BETWEEN 1 AND 12),
    data_credito        DATE          NOT NULL,
    natureza_id         BIGINT        NOT NULL REFERENCES receita.natureza_receita (id),
    fonte_id            BIGINT        NOT NULL REFERENCES receita.fonte_recurso (id),
    valor               NUMERIC(15,2) NOT NULL CHECK (valor > 0),
    tipo_documento      VARCHAR(20)   NOT NULL,
    numero_documento    VARCHAR(60),
    historico           VARCHAR(500),
    origem              VARCHAR(15)   NOT NULL DEFAULT 'MANUAL',
    situacao            VARCHAR(15)   NOT NULL DEFAULT 'REGISTRADA',
    estornado_em        TIMESTAMPTZ,
    estornado_por       VARCHAR(100),
    motivo_estorno      VARCHAR(500),
    criado_em           TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por          VARCHAR(100)  NOT NULL,
    alterado_em         TIMESTAMPTZ,
    alterado_por        VARCHAR(100),
    versao              BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT ck_arrecadacao_exercicio CHECK (exercicio = EXTRACT(YEAR FROM data_credito))
);

CREATE INDEX ix_arrecadacao_ug_periodo ON receita.arrecadacao (unidade_gestora_id, exercicio, competencia);
CREATE INDEX ix_arrecadacao_classificacao ON receita.arrecadacao (natureza_id, fonte_id);

-- Mesmo documento não pode ser lançado duas vezes na mesma UG (estornados não contam)
CREATE UNIQUE INDEX uk_arrecadacao_documento ON receita.arrecadacao (unidade_gestora_id, tipo_documento, numero_documento)
    WHERE numero_documento IS NOT NULL AND situacao <> 'ESTORNADA';
