-- Módulo de Contratos, etapa 2 (pedido de Henrique, 18/12/2026): aditivos e reajustes.
-- Termo aditivo: muda valor (acréscimo/supressão) e/ou prorroga a vigência.
-- Apostilamento de reajuste: aplica um índice sobre o valor, sem mudar a vigência.
-- O contrato guarda a vigência e o valor atualizados (recalculados a cada alteração) para pesquisa e aviso de vencimento.

ALTER TABLE contratos.item_apoio DROP CONSTRAINT item_apoio_tipo_check;
ALTER TABLE contratos.item_apoio ADD CONSTRAINT item_apoio_tipo_check
    CHECK (tipo IN ('CLASSIFICACAO', 'MODALIDADE', 'FUNDAMENTACAO', 'DISPOSITIVO_LEGAL', 'CENTRO_CUSTO',
                    'MODALIDADE_GARANTIA', 'INDICE_REAJUSTE', 'TIPO_ANEXO', 'TIPO_ADITIVO'));

ALTER TABLE contratos.contrato ADD COLUMN data_final_atual DATE;
ALTER TABLE contratos.contrato ADD COLUMN valor_atual NUMERIC(15,2);
UPDATE contratos.contrato SET data_final_atual = data_final, valor_atual = valor_original;
ALTER TABLE contratos.contrato ALTER COLUMN data_final_atual SET NOT NULL;
ALTER TABLE contratos.contrato ALTER COLUMN valor_atual SET NOT NULL;

DROP INDEX contratos.ix_contrato_data_final;
CREATE INDEX ix_contrato_data_final_atual ON contratos.contrato (data_final_atual);

CREATE TABLE contratos.aditivo (
    id                          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    contrato_id                 BIGINT        NOT NULL REFERENCES contratos.contrato (id),
    especie                     VARCHAR(20)   NOT NULL CHECK (especie IN ('ADITIVO', 'REAJUSTE')),
    nome                        VARCHAR(100)  NOT NULL,
    tipo_aditivo_id             BIGINT        REFERENCES contratos.item_apoio (id),
    indice_reajuste_id          BIGINT        REFERENCES contratos.item_apoio (id),
    percentual_indice           NUMERIC(7,4),
    valor                       NUMERIC(15,2) NOT NULL DEFAULT 0,  -- com sinal: negativo é supressão
    data_assinatura             DATE,
    data_publicacao             DATE,
    data_inicio_vigencia        DATE,
    prazo_vigencia              INTEGER       CHECK (prazo_vigencia > 0),
    unidade_prazo               VARCHAR(10)   CHECK (unidade_prazo IN ('DIAS', 'MESES')),
    data_final                  DATE,
    com_garantia                BOOLEAN       NOT NULL DEFAULT FALSE,
    garantia_percentual         NUMERIC(5,2),
    garantia_valor              NUMERIC(15,2),
    garantia_modalidade_id      BIGINT        REFERENCES contratos.item_apoio (id),
    garantia_data_recebimento   DATE,
    garantia_data_devolucao     DATE,
    observacao                  VARCHAR(2000),
    criado_em                   TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por                  VARCHAR(100)  NOT NULL,
    alterado_em                 TIMESTAMPTZ,
    alterado_por                VARCHAR(100),
    versao                      BIGINT        NOT NULL DEFAULT 0
);

CREATE INDEX ix_aditivo_contrato ON contratos.aditivo (contrato_id);

-- Tipos de aditivo do sistema atual (lista mantida pelo Gestor/Administrador)
INSERT INTO contratos.item_apoio (tipo, descricao, criado_por) VALUES
    ('TIPO_ADITIVO', 'Prorrogação do prazo contratual', 'carga-inicial'),
    ('TIPO_ADITIVO', 'Acréscimo de valor por aumento de quantitativo', 'carga-inicial'),
    ('TIPO_ADITIVO', 'Acréscimo de valor por inclusão de itens, lotes ou itens de lotes', 'carga-inicial'),
    ('TIPO_ADITIVO', 'Acréscimo de valor e prorrogação do prazo contratual', 'carga-inicial'),
    ('TIPO_ADITIVO', 'Supressão de valor', 'carga-inicial'),
    ('TIPO_ADITIVO', 'Reequilíbrio econômico-financeiro', 'carga-inicial'),
    ('TIPO_ADITIVO', 'Alteração da natureza ou razão social do fornecedor', 'carga-inicial'),
    ('TIPO_ADITIVO', 'Alteração de dotação orçamentária', 'carga-inicial'),
    ('TIPO_ADITIVO', 'Modificação da forma de pagamento', 'carga-inicial'),
    ('TIPO_ADITIVO', 'Modificação do projeto ou das especificações técnicas', 'carga-inicial'),
    ('TIPO_ADITIVO', 'Prorrogação de parceria', 'carga-inicial'),
    ('TIPO_ADITIVO', 'Acréscimo de valor e prorrogação de parceria', 'carga-inicial'),
    ('TIPO_ADITIVO', 'Alteração de Plano de Trabalho', 'carga-inicial'),
    ('TIPO_ADITIVO', 'Outros', 'carga-inicial');
