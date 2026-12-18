-- Execução orçamentária (pedido de Henrique, 18/12/2026): créditos adicionais, remanejamentos e saldo das
-- dotações da LOA, usando os empenhos de Contratos, ARP (contratos da ata) e Despesa sem contrato.
--
-- Uma alteração orçamentária (crédito suplementar, especial, extraordinário ou remanejamento) nasce como
-- rascunho e só muda o orçamento quando é efetivada. Cada item acrescenta ou reduz o valor de uma dotação.
-- Crédito especial (e o extraordinário, quando preciso) cria dotação nova: ela entra na tabela de dotações
-- com valor inicial zero e aponta para a alteração que a criou.

CREATE TABLE orcamento.alteracao_orcamentaria (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    loa_id            BIGINT        NOT NULL REFERENCES orcamento.loa (id),
    numero            INTEGER       NOT NULL CHECK (numero > 0),
    tipo              VARCHAR(20)   NOT NULL
                      CHECK (tipo IN ('SUPLEMENTAR', 'ESPECIAL', 'EXTRAORDINARIO', 'REMANEJAMENTO')),
    recurso           VARCHAR(30)
                      CHECK (recurso IN ('SUPERAVIT_FINANCEIRO', 'EXCESSO_ARRECADACAO', 'ANULACAO_DOTACOES',
                                         'OPERACAO_CREDITO')),
    tipo_ato          VARCHAR(30),
    numero_ato        VARCHAR(30),
    data_ato          DATE,
    data_publicacao   DATE,
    justificativa     VARCHAR(2000),
    situacao          VARCHAR(20)   NOT NULL DEFAULT 'RASCUNHO' CHECK (situacao IN ('RASCUNHO', 'EFETIVADA')),
    efetivada_em      TIMESTAMPTZ,
    efetivada_por     VARCHAR(100),
    criado_em         TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por        VARCHAR(100)  NOT NULL,
    alterado_em       TIMESTAMPTZ,
    alterado_por      VARCHAR(100),
    versao            BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT uk_alteracao_numero UNIQUE (loa_id, numero)
);

CREATE TABLE orcamento.alteracao_item (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    alteracao_id        BIGINT        NOT NULL REFERENCES orcamento.alteracao_orcamentaria (id) ON DELETE CASCADE,
    operacao            VARCHAR(10)   NOT NULL CHECK (operacao IN ('ACRESCIMO', 'REDUCAO')),
    -- dotação existente; numa dotação nova fica vazia até a efetivação e os campos abaixo dizem qual é
    dotacao_id          BIGINT        REFERENCES orcamento.dotacao_inicial (id),
    unidade_gestora_id  BIGINT        REFERENCES comum.unidade_gestora (id),
    funcao_id           BIGINT        REFERENCES orcamento.classificacao_despesa (id),
    subfuncao_id        BIGINT        REFERENCES orcamento.classificacao_despesa (id),
    programa_id         BIGINT        REFERENCES orcamento.classificacao_despesa (id),
    acao_id             BIGINT        REFERENCES orcamento.classificacao_despesa (id),
    natureza_id         BIGINT        REFERENCES orcamento.classificacao_despesa (id),
    fonte_id            BIGINT        REFERENCES receita.fonte_recurso (id),
    valor               NUMERIC(15,2) NOT NULL CHECK (valor > 0),
    CONSTRAINT ck_alteracao_item_dotacao CHECK (
        dotacao_id IS NOT NULL
        OR (unidade_gestora_id IS NOT NULL AND funcao_id IS NOT NULL AND subfuncao_id IS NOT NULL
            AND programa_id IS NOT NULL AND acao_id IS NOT NULL AND natureza_id IS NOT NULL
            AND fonte_id IS NOT NULL AND operacao = 'ACRESCIMO'))
);
CREATE INDEX ix_alteracao_item_alteracao ON orcamento.alteracao_item (alteracao_id);
CREATE INDEX ix_alteracao_item_dotacao ON orcamento.alteracao_item (dotacao_id);

-- Dotação criada por crédito especial/extraordinário: valor inicial zero e referência à alteração
ALTER TABLE orcamento.dotacao_inicial ADD COLUMN alteracao_id BIGINT
    REFERENCES orcamento.alteracao_orcamentaria (id);
ALTER TABLE orcamento.dotacao_inicial DROP CONSTRAINT IF EXISTS dotacao_inicial_valor_check;
ALTER TABLE orcamento.dotacao_inicial ADD CONSTRAINT ck_dotacao_valor
    CHECK (valor > 0 OR (valor = 0 AND alteracao_id IS NOT NULL));
