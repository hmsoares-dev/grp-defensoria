-- Arquivos da POS e da PLOA (PDF, planilha) guardados no sistema (pedido de Henrique, 20/12/2026).
-- Ficam por exercício + etapa, como os arquivos da LOA.

CREATE TABLE orcamento.proposta_arquivo (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    exercicio      SMALLINT     NOT NULL,
    etapa          VARCHAR(4)   NOT NULL CHECK (etapa IN ('POS', 'PLOA')),
    titulo         VARCHAR(200) NOT NULL,
    nome_arquivo   VARCHAR(255) NOT NULL,
    tipo_conteudo  VARCHAR(100) NOT NULL,
    tamanho        BIGINT       NOT NULL,
    conteudo       BYTEA        NOT NULL,
    criado_em      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    criado_por     VARCHAR(100) NOT NULL,
    alterado_em    TIMESTAMPTZ,
    alterado_por   VARCHAR(100),
    versao         BIGINT       NOT NULL DEFAULT 0
);

CREATE INDEX ix_proposta_arquivo ON orcamento.proposta_arquivo (exercicio, etapa);
