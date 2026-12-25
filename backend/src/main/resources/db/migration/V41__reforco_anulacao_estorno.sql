-- Reforço, anulação e estorno na execução financeira (pedido de Henrique, 25/12/2026).
-- O documento original não é apagado: cada ato fica nesta tabela, com data e motivo, e o valor do
-- documento (empenho, nota, programação ou pagamento) passa a ser o valor vigente depois dele.

CREATE TABLE contratos.movimento_execucao (
    id                         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    contrato_id                BIGINT        REFERENCES contratos.contrato (id),
    despesa_id                 BIGINT        REFERENCES contratos.despesa_sem_contrato (id),
    empenho_id                 BIGINT        REFERENCES contratos.empenho (id),
    nota_lancamento_id         BIGINT        REFERENCES contratos.nota_lancamento (id),
    programacao_desembolso_id  BIGINT        REFERENCES contratos.programacao_desembolso (id),
    pagamento_id               BIGINT        REFERENCES contratos.pagamento (id),
    tipo                       VARCHAR(20)   NOT NULL,
    numero_documento           VARCHAR(60)   NOT NULL,
    numero_movimento           VARCHAR(30),
    data_movimento             DATE          NOT NULL,
    valor                      NUMERIC(15,2) NOT NULL CHECK (valor > 0),
    motivo                     VARCHAR(1000) NOT NULL,
    criado_em                  TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por                 VARCHAR(100)  NOT NULL,
    alterado_em                TIMESTAMPTZ,
    alterado_por               VARCHAR(100),
    versao                     BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT ck_movimento_dono CHECK (num_nonnulls(contrato_id, despesa_id) = 1),
    CONSTRAINT ck_movimento_documento
        CHECK (num_nonnulls(empenho_id, nota_lancamento_id, programacao_desembolso_id, pagamento_id) = 1),
    CONSTRAINT ck_movimento_tipo CHECK (
        (empenho_id IS NOT NULL AND tipo IN ('REFORCO', 'ANULACAO'))
        OR (programacao_desembolso_id IS NOT NULL AND tipo = 'CANCELAMENTO')
        OR ((nota_lancamento_id IS NOT NULL OR pagamento_id IS NOT NULL) AND tipo = 'ESTORNO'))
);
CREATE INDEX ix_movimento_contrato ON contratos.movimento_execucao (contrato_id);
CREATE INDEX ix_movimento_despesa ON contratos.movimento_execucao (despesa_id);
CREATE INDEX ix_movimento_empenho ON contratos.movimento_execucao (empenho_id);
CREATE INDEX ix_movimento_nota ON contratos.movimento_execucao (nota_lancamento_id);
CREATE INDEX ix_movimento_programacao ON contratos.movimento_execucao (programacao_desembolso_id);
CREATE INDEX ix_movimento_pagamento ON contratos.movimento_execucao (pagamento_id);

-- Meses atingidos pelo reforço ou pela anulação do empenho
CREATE TABLE contratos.movimento_execucao_mes (
    movimento_id  BIGINT        NOT NULL REFERENCES contratos.movimento_execucao (id) ON DELETE CASCADE,
    mes           SMALLINT      NOT NULL CHECK (mes BETWEEN 1 AND 12),
    valor         NUMERIC(15,2) NOT NULL CHECK (valor > 0),
    PRIMARY KEY (movimento_id, mes)
);

-- Documento todo anulado ou estornado fica com valor zero
ALTER TABLE contratos.empenho DROP CONSTRAINT empenho_valor_check;
ALTER TABLE contratos.empenho ADD CONSTRAINT empenho_valor_check CHECK (valor >= 0);
ALTER TABLE contratos.nota_lancamento DROP CONSTRAINT nota_lancamento_valor_check;
ALTER TABLE contratos.nota_lancamento ADD CONSTRAINT nota_lancamento_valor_check CHECK (valor >= 0);
ALTER TABLE contratos.programacao_desembolso DROP CONSTRAINT programacao_desembolso_valor_check;
ALTER TABLE contratos.programacao_desembolso ADD CONSTRAINT programacao_desembolso_valor_check CHECK (valor >= 0);
ALTER TABLE contratos.pagamento DROP CONSTRAINT pagamento_valor_pago_check;
ALTER TABLE contratos.pagamento ADD CONSTRAINT pagamento_valor_pago_check CHECK (valor_pago >= 0);

COMMENT ON COLUMN contratos.empenho.valor IS 'Valor vigente: original + reforços - anulações';
COMMENT ON COLUMN contratos.nota_lancamento.valor IS 'Valor vigente: original - estornos';
COMMENT ON COLUMN contratos.programacao_desembolso.valor IS 'Valor vigente: original - cancelamentos';
COMMENT ON COLUMN contratos.pagamento.valor_pago IS 'Valor vigente: documento - desconto - estornos';
