-- Limites e prazos de lei em Tabelas, calendário de dias sem expediente, ateste antes da liquidação e retenção de
-- impostos no pagamento (pedido de Henrique em 25/12/2026).

-- 1) Limites e prazos que estavam no código. Os valores iniciais mantêm o que já valia.
INSERT INTO comum.regra_vigencia (regra, valor, inicio, motivo, criado_por) VALUES
    ('CONTRATO_ACRESCIMO_MAXIMO', '25', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('CONTRATO_ACRESCIMO_MAXIMO_REFORMA', '50', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('CONTRATO_GARANTIA_MAXIMA', '5', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('CONTRATO_GARANTIA_MAXIMA_JUSTIFICADA', '10', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('SANCAO_PRAZO_DEFESA', '15', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('SANCAO_PRAZO_RECURSO', '15', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('SANCAO_PRAZO_REGISTRO', '15', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('SANCAO_MULTA_MINIMA', '0.5', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('SANCAO_MULTA_MAXIMA', '30', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('SANCAO_IMPEDIMENTO_MAXIMO', '36', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('SANCAO_INIDONEIDADE_MINIMA', '36', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('SANCAO_INIDONEIDADE_MAXIMA', '72', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('LICITACAO_MINIMO_PRECOS', '3', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('LICITACAO_VALIDADE_PAINEL_PRECOS', '12', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('LICITACAO_VALIDADE_CONTRATACAO_SIMILAR', '12', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('LICITACAO_VALIDADE_MIDIA_ESPECIALIZADA', '6', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('LICITACAO_VALIDADE_FORNECEDOR', '6', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('LICITACAO_VALIDADE_NOTA_FISCAL', '12', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('LICITACAO_DISPENSA_OBRAS', '130984.2', DATE '2000-01-01', 'Decreto 12.807/2025, valores de 2026. Os de anos anteriores não foram cadastrados.', 'migracao'),
    ('LICITACAO_DISPENSA_COMPRAS', '65492.11', DATE '2000-01-01', 'Decreto 12.807/2025, valores de 2026. Os de anos anteriores não foram cadastrados.', 'migracao'),
    ('OBRA_FARO_VALOR', '2000000', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('OBRA_FARO_PRAZO', '10', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('OBRA_RECEBIMENTO_PROVISORIO', '15', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('OBRA_RECEBIMENTO_DEFINITIVO', '90', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('OBRA_GARANTIA_MINIMA', '5', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('GERAL_LIQUIDACAO_SEM_ATESTE', 'PERMITE', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao');

-- 2) Ordem da despesa: empenho, ateste, liquidação e pagamento. As notas de antes desta versão não são afetadas.
INSERT INTO comum.regra_vigencia (regra, valor, inicio, fim, motivo, criado_por) VALUES
    ('DESPESA_ATESTE_ANTES_DA_LIQUIDACAO', 'NAO_EXIGE', DATE '2000-01-01', CURRENT_DATE - 1,
     'Como o GRP funcionava antes desta regra.', 'migracao'),
    ('DESPESA_ATESTE_ANTES_DA_LIQUIDACAO', 'EXIGE', CURRENT_DATE, NULL,
     'Ordem da despesa definida pela Defensoria em 25/12/2026.', 'migracao');

ALTER TABLE contratos.nota_lancamento ADD COLUMN ateste_id BIGINT REFERENCES contratos.ateste (id);
CREATE INDEX ix_nota_lancamento_ateste ON contratos.nota_lancamento (ateste_id);
COMMENT ON COLUMN contratos.nota_lancamento.ateste_id IS 'Fatura atestada que a nota liquida; vazio nas notas anteriores à V46';

-- 3) Dias sem expediente, que não contam nos prazos em dias úteis (antes fixos no código)
CREATE TABLE comum.dia_nao_util (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    nome            VARCHAR(100) NOT NULL,
    tipo            VARCHAR(10)  NOT NULL CHECK (tipo IN ('TODO_ANO', 'PASCOA', 'DATA_UNICA')),
    dia             SMALLINT,
    mes             SMALLINT,
    dias_da_pascoa  SMALLINT,
    inicio          DATE         NOT NULL,
    fim             DATE,
    motivo          VARCHAR(500) NOT NULL,
    motivo_fim      VARCHAR(500),
    criado_em       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    criado_por      VARCHAR(100) NOT NULL,
    alterado_em     TIMESTAMPTZ,
    alterado_por    VARCHAR(100),
    versao          BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT ck_dia_nao_util_periodo CHECK (fim IS NULL OR fim >= inicio),
    CONSTRAINT ck_dia_nao_util_tipo CHECK (
        (tipo = 'TODO_ANO' AND dia BETWEEN 1 AND 31 AND mes BETWEEN 1 AND 12 AND dias_da_pascoa IS NULL)
        OR (tipo = 'PASCOA' AND dias_da_pascoa IS NOT NULL AND dia IS NULL AND mes IS NULL)
        OR (tipo = 'DATA_UNICA' AND fim = inicio AND dia IS NULL AND mes IS NULL AND dias_da_pascoa IS NULL))
);
INSERT INTO comum.dia_nao_util (nome, tipo, dia, mes, dias_da_pascoa, inicio, motivo, criado_por) VALUES
    ('Confraternização Universal', 'TODO_ANO', 1, 1, NULL, DATE '2000-01-01', 'Feriado nacional.', 'migracao'),
    ('Aniversário da cidade de São Paulo', 'TODO_ANO', 25, 1, NULL, DATE '2000-01-01', 'Feriado municipal.', 'migracao'),
    ('Tiradentes', 'TODO_ANO', 21, 4, NULL, DATE '2000-01-01', 'Feriado nacional.', 'migracao'),
    ('Dia do Trabalho', 'TODO_ANO', 1, 5, NULL, DATE '2000-01-01', 'Feriado nacional.', 'migracao'),
    ('Revolução Constitucionalista', 'TODO_ANO', 9, 7, NULL, DATE '2000-01-01', 'Feriado estadual.', 'migracao'),
    ('Independência do Brasil', 'TODO_ANO', 7, 9, NULL, DATE '2000-01-01', 'Feriado nacional.', 'migracao'),
    ('Nossa Senhora Aparecida', 'TODO_ANO', 12, 10, NULL, DATE '2000-01-01', 'Feriado nacional.', 'migracao'),
    ('Finados', 'TODO_ANO', 2, 11, NULL, DATE '2000-01-01', 'Feriado nacional.', 'migracao'),
    ('Proclamação da República', 'TODO_ANO', 15, 11, NULL, DATE '2000-01-01', 'Feriado nacional.', 'migracao'),
    ('Consciência Negra', 'TODO_ANO', 20, 11, NULL, DATE '2000-01-01', 'Feriado nacional.', 'migracao'),
    ('Natal', 'TODO_ANO', 25, 12, NULL, DATE '2000-01-01', 'Feriado nacional.', 'migracao'),
    ('Carnaval (segunda-feira)', 'PASCOA', NULL, NULL, -48, DATE '2000-01-01', 'Já contava como dia sem expediente no GRP.', 'migracao'),
    ('Carnaval (terça-feira)', 'PASCOA', NULL, NULL, -47, DATE '2000-01-01', 'Já contava como dia sem expediente no GRP.', 'migracao'),
    ('Sexta-feira Santa', 'PASCOA', NULL, NULL, -2, DATE '2000-01-01', 'Feriado nacional.', 'migracao'),
    ('Corpus Christi', 'PASCOA', NULL, NULL, 60, DATE '2000-01-01', 'Já contava como dia sem expediente no GRP.', 'migracao');

-- 4) Reforma de edifício ou de equipamento tem outro limite de acréscimo (art. 125 da Lei 14.133/2021)
ALTER TABLE contratos.contrato ADD COLUMN reforma BOOLEAN NOT NULL DEFAULT FALSE;

-- 5) Impostos retidos no pagamento, com a alíquota de cada período
CREATE TABLE contratos.tributo_retencao (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    nome          VARCHAR(100) NOT NULL,
    descricao     VARCHAR(500),
    criado_em     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    criado_por    VARCHAR(100) NOT NULL,
    alterado_em   TIMESTAMPTZ,
    alterado_por  VARCHAR(100),
    versao        BIGINT       NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX uq_tributo_retencao_nome ON contratos.tributo_retencao (lower(nome));

CREATE TABLE contratos.aliquota_tributo (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    tributo_id    BIGINT       NOT NULL REFERENCES contratos.tributo_retencao (id),
    aliquota      NUMERIC(7,4) NOT NULL CHECK (aliquota BETWEEN 0 AND 100),
    inicio        DATE         NOT NULL,
    fim           DATE,
    motivo        VARCHAR(500) NOT NULL,
    criado_em     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    criado_por    VARCHAR(100) NOT NULL,
    alterado_em   TIMESTAMPTZ,
    alterado_por  VARCHAR(100),
    versao        BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT ck_aliquota_tributo_periodo CHECK (fim IS NULL OR fim >= inicio),
    CONSTRAINT uq_aliquota_tributo_inicio UNIQUE (tributo_id, inicio)
);

CREATE TABLE contratos.retencao_pagamento (
    pagamento_id  BIGINT        NOT NULL REFERENCES contratos.pagamento (id) ON DELETE CASCADE,
    tributo_id    BIGINT        NOT NULL REFERENCES contratos.tributo_retencao (id),
    aliquota      NUMERIC(7,4)  NOT NULL CHECK (aliquota BETWEEN 0 AND 100),
    base_calculo  NUMERIC(15,2) NOT NULL CHECK (base_calculo > 0),
    valor         NUMERIC(15,2) NOT NULL CHECK (valor >= 0),
    PRIMARY KEY (pagamento_id, tributo_id)
);
COMMENT ON TABLE contratos.retencao_pagamento IS 'Imposto retido em cada pagamento, com a alíquota usada na época';

WITH novos AS (
    INSERT INTO contratos.tributo_retencao (nome, descricao, criado_por) VALUES
        ('IRRF: bens e serviços com material', 'IN RFB 1.234/2012, anexo I (código 6147): bens em geral, energia elétrica, serviço com emprego de material.', 'migracao'),
        ('IRRF: transporte de passageiros', 'IN RFB 1.234/2012, anexo I (código 6175).', 'migracao'),
        ('IRRF: demais serviços', 'IN RFB 1.234/2012, anexo I (código 6190): limpeza, vigilância, locação de mão de obra, telefone, água e demais serviços.', 'migracao'),
        ('INSS: cessão de mão de obra', 'Lei 8.212/1991, art. 31, sobre o valor bruto da nota.', 'migracao'),
        ('ISS', 'A alíquota depende do município e do serviço: confira na nota fiscal. A sugestão é o máximo da LC 116/2003 (5%).', 'migracao')
    RETURNING id, nome)
INSERT INTO contratos.aliquota_tributo (tributo_id, aliquota, inicio, motivo, criado_por)
SELECT id, CASE nome WHEN 'IRRF: bens e serviços com material' THEN 1.2 WHEN 'IRRF: transporte de passageiros' THEN 2.4
                     WHEN 'IRRF: demais serviços' THEN 4.8 WHEN 'INSS: cessão de mão de obra' THEN 11 ELSE 5 END,
       DATE '2000-01-01', 'Alíquota inicial do GRP. Confira com a Contabilidade.', 'migracao'
  FROM novos;
