-- Regras que o Administrador muda em Tabelas, sem alterar o código, com início, fim e histórico
-- (pedido de Henrique em 25/12/2026). As regras e as opções ficam no enum RegraSistema.
CREATE TABLE comum.regra_vigencia (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    regra         VARCHAR(60)  NOT NULL,
    valor         VARCHAR(60)  NOT NULL,
    inicio        DATE         NOT NULL,
    fim           DATE,
    motivo        VARCHAR(500) NOT NULL,
    criado_em     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    criado_por    VARCHAR(100) NOT NULL,
    alterado_em   TIMESTAMPTZ,
    alterado_por  VARCHAR(100),
    versao        BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT ck_regra_vigencia_periodo CHECK (fim IS NULL OR fim >= inicio),
    CONSTRAINT uq_regra_vigencia_inicio UNIQUE (regra, inicio)
);
-- Só uma vigência em aberto por regra
CREATE UNIQUE INDEX uq_regra_vigencia_aberta ON comum.regra_vigencia (regra) WHERE fim IS NULL;

INSERT INTO comum.regra_vigencia (regra, valor, inicio, motivo, criado_por) VALUES
    ('RECEITA_RESTITUICAO_ANO_ANTERIOR', 'ANO_DO_LANCAMENTO', DATE '2000-01-01',
     'Regra inicial, definida pela Defensoria em 25/12/2026.', 'migracao'),
    ('RECEITA_DEDUCAO_ANO_ANTERIOR', 'ANO_DO_LANCAMENTO', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('RECEITA_ESTORNO_ANO_ANTERIOR', 'ANO_DO_LANCAMENTO', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao');
