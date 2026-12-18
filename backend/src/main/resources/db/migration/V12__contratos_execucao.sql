-- Módulo de Contratos, etapa 3 (pedido de Henrique, 18/12/2026): execução financeira do contrato.
-- Cadeia do sistema atual: empenho -> nota de lançamento (liquidação) -> programação de desembolso -> pagamento.
-- Por ora digitados no GRP; o empenho aponta para uma dotação da LOA (módulo de Orçamento).

CREATE TABLE contratos.empenho (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    contrato_id         BIGINT        NOT NULL REFERENCES contratos.contrato (id),
    unidade_gestora_id  BIGINT        NOT NULL REFERENCES comum.unidade_gestora (id),
    ano                 SMALLINT      NOT NULL,
    numero              VARCHAR(20)   NOT NULL,
    data_emissao        DATE          NOT NULL,
    dotacao_id          BIGINT        NOT NULL,  -- orcamento.dotacao_inicial (outro módulo, sem FK)
    fornecedor_id       BIGINT        NOT NULL REFERENCES contratos.fornecedor (id),
    processo            VARCHAR(30),
    nota_reserva        VARCHAR(30),
    valor               NUMERIC(15,2) NOT NULL CHECK (valor > 0),
    observacao          VARCHAR(2000),
    criado_em           TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por          VARCHAR(100)  NOT NULL,
    alterado_em         TIMESTAMPTZ,
    alterado_por        VARCHAR(100),
    versao              BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT uq_empenho_numero UNIQUE (unidade_gestora_id, ano, numero)
);
CREATE INDEX ix_empenho_contrato ON contratos.empenho (contrato_id);
CREATE INDEX ix_empenho_dotacao ON contratos.empenho (dotacao_id);

-- Programação mensal do empenho (um valor por mês)
CREATE TABLE contratos.empenho_mes (
    empenho_id  BIGINT        NOT NULL REFERENCES contratos.empenho (id) ON DELETE CASCADE,
    mes         SMALLINT      NOT NULL CHECK (mes BETWEEN 1 AND 12),
    valor       NUMERIC(15,2) NOT NULL CHECK (valor >= 0),
    PRIMARY KEY (empenho_id, mes)
);

CREATE TABLE contratos.nota_lancamento (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    empenho_id          BIGINT        NOT NULL REFERENCES contratos.empenho (id),
    ano                 SMALLINT      NOT NULL,
    numero              VARCHAR(20)   NOT NULL,
    data_lancamento     DATE          NOT NULL,
    mes_referencia      SMALLINT      NOT NULL CHECK (mes_referencia BETWEEN 1 AND 12),
    valor               NUMERIC(15,2) NOT NULL CHECK (valor > 0),
    observacao          VARCHAR(2000),
    criado_em           TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por          VARCHAR(100)  NOT NULL,
    alterado_em         TIMESTAMPTZ,
    alterado_por        VARCHAR(100),
    versao              BIGINT        NOT NULL DEFAULT 0
);
CREATE INDEX ix_nota_lancamento_empenho ON contratos.nota_lancamento (empenho_id);

CREATE TABLE contratos.programacao_desembolso (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    nota_lancamento_id  BIGINT        NOT NULL REFERENCES contratos.nota_lancamento (id),
    ano                 SMALLINT      NOT NULL,
    numero              VARCHAR(20)   NOT NULL,
    data_programacao    DATE          NOT NULL,
    valor               NUMERIC(15,2) NOT NULL CHECK (valor > 0),
    observacao          VARCHAR(2000),
    criado_em           TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por          VARCHAR(100)  NOT NULL,
    alterado_em         TIMESTAMPTZ,
    alterado_por        VARCHAR(100),
    versao              BIGINT        NOT NULL DEFAULT 0
);
CREATE INDEX ix_programacao_desembolso_nl ON contratos.programacao_desembolso (nota_lancamento_id);

CREATE TABLE contratos.pagamento (
    id                          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    programacao_desembolso_id   BIGINT        NOT NULL REFERENCES contratos.programacao_desembolso (id),
    tipo_documento              VARCHAR(20)   NOT NULL CHECK (tipo_documento IN ('NOTA_FISCAL', 'FATURA', 'OUTROS')),
    numero_documento            VARCHAR(30)   NOT NULL,
    data_emissao                DATE,
    data_vencimento             DATE,
    data_pagamento              DATE          NOT NULL,
    parcela                     SMALLINT      CHECK (parcela > 0),
    total_parcelas              SMALLINT      CHECK (total_parcelas > 0),
    valor_documento             NUMERIC(15,2) NOT NULL CHECK (valor_documento > 0),
    desconto                    NUMERIC(15,2) NOT NULL DEFAULT 0 CHECK (desconto >= 0),
    valor_pago                  NUMERIC(15,2) NOT NULL CHECK (valor_pago > 0),
    recolhe_previdencia         BOOLEAN       NOT NULL DEFAULT FALSE,
    ordem_bancaria              VARCHAR(20),
    observacao                  VARCHAR(2000),
    criado_em                   TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por                  VARCHAR(100)  NOT NULL,
    alterado_em                 TIMESTAMPTZ,
    alterado_por                VARCHAR(100),
    versao                      BIGINT        NOT NULL DEFAULT 0
);
CREATE INDEX ix_pagamento_pd ON contratos.pagamento (programacao_desembolso_id);
