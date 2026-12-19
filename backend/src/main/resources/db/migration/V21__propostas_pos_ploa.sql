-- POS e PLOA (pedido de Henrique, 19/12/2026): para comparar a LOA aprovada com o que a Defensoria propôs
-- (POS, Proposta Orçamentária Setorial) e com o que o Governo mandou à ALESP (PLOA, Projeto da LOA).
-- Uma linha por exercício + UG + programa de trabalho + natureza + fonte (a mesma chave da dotação da LOA),
-- com os dois valores. O valor da LOA vem de orcamento.dotacao_inicial. Não depende de a LOA já existir.

CREATE TABLE orcamento.proposta_orcamentaria (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    exercicio           SMALLINT      NOT NULL,
    unidade_gestora_id  BIGINT        NOT NULL REFERENCES comum.unidade_gestora (id),
    funcao_id           BIGINT        NOT NULL REFERENCES orcamento.classificacao_despesa (id),
    subfuncao_id        BIGINT        NOT NULL REFERENCES orcamento.classificacao_despesa (id),
    programa_id         BIGINT        NOT NULL REFERENCES orcamento.classificacao_despesa (id),
    acao_id             BIGINT        NOT NULL REFERENCES orcamento.classificacao_despesa (id),
    natureza_id         BIGINT        NOT NULL REFERENCES orcamento.classificacao_despesa (id),
    fonte_id            BIGINT        NOT NULL REFERENCES receita.fonte_recurso (id),
    valor_pos           NUMERIC(15,2) CHECK (valor_pos >= 0),
    valor_ploa          NUMERIC(15,2) CHECK (valor_ploa >= 0),
    criado_em           TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por          VARCHAR(100)  NOT NULL,
    alterado_em         TIMESTAMPTZ,
    alterado_por        VARCHAR(100),
    versao              BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT ck_proposta_algum_valor CHECK (valor_pos IS NOT NULL OR valor_ploa IS NOT NULL),
    CONSTRAINT uk_proposta_orcamentaria UNIQUE (exercicio, unidade_gestora_id, funcao_id, subfuncao_id, programa_id,
                                                acao_id, natureza_id, fonte_id)
);

CREATE INDEX ix_proposta_exercicio ON orcamento.proposta_orcamentaria (exercicio);
