-- Receita: estorno em lançamento separado, restituição, dedução e repasse do Tesouro à parte
-- (aprovado por Henrique em 25/12/2026; o repasse como transferência financeira, em 06/12/2026).

-- Repasse do Tesouro: transferência financeira, sem natureza de receita e fora do Previsto x realizado
ALTER TABLE receita.arrecadacao ADD COLUMN tipo VARCHAR(25) NOT NULL DEFAULT 'RECEITA';
ALTER TABLE receita.arrecadacao ALTER COLUMN natureza_id DROP NOT NULL;
ALTER TABLE receita.arrecadacao ADD CONSTRAINT ck_arrecadacao_tipo CHECK (
    (tipo = 'RECEITA' AND natureza_id IS NOT NULL) OR (tipo = 'TRANSFERENCIA_TESOURO' AND natureza_id IS NULL));

-- Soma dos estornos, restituições e deduções. O banco garante que não passa do valor recebido
ALTER TABLE receita.arrecadacao ADD COLUMN valor_devolvido NUMERIC(15,2) NOT NULL DEFAULT 0;

-- Cada ato que diminui a receita é um lançamento próprio, com data e competência próprias
CREATE TABLE receita.movimento_receita (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    arrecadacao_id    BIGINT        NOT NULL REFERENCES receita.arrecadacao (id),
    tipo              VARCHAR(15)   NOT NULL CHECK (tipo IN ('ESTORNO', 'RESTITUICAO', 'DEDUCAO')),
    exercicio         SMALLINT      NOT NULL,
    competencia       SMALLINT      NOT NULL CHECK (competencia BETWEEN 1 AND 12),
    data_movimento    DATE          NOT NULL,
    -- data em que conta nos totais: a do movimento ou, conforme a regra do sistema, o fim do ano da receita
    data_efeito       DATE          NOT NULL,
    diminui_receita   BOOLEAN       NOT NULL DEFAULT TRUE,
    valor             NUMERIC(15,2) NOT NULL CHECK (valor > 0),
    numero_documento  VARCHAR(60),
    motivo            VARCHAR(500)  NOT NULL,
    criado_em         TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por        VARCHAR(100)  NOT NULL,
    alterado_em       TIMESTAMPTZ,
    alterado_por      VARCHAR(100),
    versao            BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT ck_movimento_receita_exercicio CHECK (exercicio = EXTRACT(YEAR FROM data_efeito))
);
CREATE INDEX ix_movimento_receita_arrecadacao ON receita.movimento_receita (arrecadacao_id);
CREATE INDEX ix_movimento_receita_periodo ON receita.movimento_receita (exercicio, competencia);

-- Estornos antigos: até aqui a receita estornada saía dos totais no próprio mês dela. O lançamento é criado com a
-- data e a competência da receita, para que nenhum total já fechado mude. Quem registrou e quando ficam preservados.
INSERT INTO receita.movimento_receita
    (arrecadacao_id, tipo, exercicio, competencia, data_movimento, data_efeito, valor, motivo, criado_em, criado_por)
SELECT id, 'ESTORNO', exercicio, competencia, data_credito, data_credito, valor,
       COALESCE(motivo_estorno, 'Estorno anterior, sem motivo registrado'),
       COALESCE(estornado_em, now()), COALESCE(estornado_por, 'migracao')
FROM receita.arrecadacao WHERE situacao = 'ESTORNADA';
UPDATE receita.arrecadacao SET valor_devolvido = valor WHERE situacao = 'ESTORNADA';

ALTER TABLE receita.arrecadacao ADD CONSTRAINT ck_arrecadacao_devolvido
    CHECK (valor_devolvido BETWEEN 0 AND valor AND (situacao <> 'ESTORNADA' OR valor_devolvido = valor));

COMMENT ON COLUMN receita.arrecadacao.valor IS 'Valor recebido, que nunca muda. O líquido é valor - valor_devolvido';
