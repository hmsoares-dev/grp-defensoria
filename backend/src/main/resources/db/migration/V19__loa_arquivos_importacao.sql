-- LOA: arquivos guardados (PDF da lei, anexos) e importação da despesa fixada a partir do PDF
-- (pedido de Henrique, 18/12/2026).

CREATE TABLE orcamento.loa_arquivo (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    loa_id         BIGINT       NOT NULL REFERENCES orcamento.loa (id),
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

CREATE INDEX ix_loa_arquivo_loa ON orcamento.loa_arquivo (loa_id);

-- A LOA do Estado detalha a despesa por GRUPO de despesa (não por elemento). Naturezas no nível do grupo,
-- usadas pela importação do PDF.
INSERT INTO orcamento.classificacao_despesa (tipo, codigo, descricao, criado_por) VALUES
    ('NATUREZA', '3.1.00.00', 'PESSOAL E ENCARGOS SOCIAIS', 'carga-inicial'),
    ('NATUREZA', '3.2.00.00', 'JUROS E ENCARGOS DA DÍVIDA', 'carga-inicial'),
    ('NATUREZA', '3.3.00.00', 'OUTRAS DESPESAS CORRENTES', 'carga-inicial'),
    ('NATUREZA', '4.4.00.00', 'INVESTIMENTOS', 'carga-inicial'),
    ('NATUREZA', '4.5.00.00', 'INVERSÕES FINANCEIRAS', 'carga-inicial'),
    ('NATUREZA', '4.6.00.00', 'AMORTIZAÇÃO DA DÍVIDA', 'carga-inicial')
ON CONFLICT (tipo, codigo) DO NOTHING;
