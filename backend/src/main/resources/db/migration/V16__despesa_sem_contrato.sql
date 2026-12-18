-- Módulo Despesa sem contrato (pedido de Henrique, 18/12/2026), com a estrutura do sistema atual
-- (/despesa/despesaSemContrato): processo com estrutura (UG), fornecedores, objeto, justificativa,
-- processo administrativo e de pagamento, status, centros de custo, anexos e a mesma execução
-- financeira dos contratos (empenho -> nota de lançamento -> programação de desembolso -> pagamento).
-- Fica no schema "contratos" porque reaproveita fornecedores, listas de apoio, empenhos e anexos.

CREATE TABLE contratos.despesa_sem_contrato (
    id                        BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    unidade_gestora_id        BIGINT        NOT NULL REFERENCES comum.unidade_gestora (id),
    processo_administrativo   VARCHAR(30)   NOT NULL,
    processo_pagamento        VARCHAR(30),
    situacao                  VARCHAR(20)   NOT NULL CHECK (situacao IN ('EM_EXECUCAO', 'ENCERRADA')),
    objeto                    VARCHAR(2000) NOT NULL,
    justificativa             VARCHAR(2000),
    classificacao_id          BIGINT        REFERENCES contratos.item_apoio (id),
    criado_em                 TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por                VARCHAR(100)  NOT NULL,
    alterado_em               TIMESTAMPTZ,
    alterado_por              VARCHAR(100),
    versao                    BIGINT        NOT NULL DEFAULT 0
);
CREATE INDEX ix_despesa_processo ON contratos.despesa_sem_contrato (processo_administrativo);

CREATE TABLE contratos.despesa_fornecedor (
    despesa_id     BIGINT NOT NULL REFERENCES contratos.despesa_sem_contrato (id) ON DELETE CASCADE,
    fornecedor_id  BIGINT NOT NULL REFERENCES contratos.fornecedor (id),
    PRIMARY KEY (despesa_id, fornecedor_id)
);

CREATE TABLE contratos.despesa_centro_custo (
    despesa_id       BIGINT NOT NULL REFERENCES contratos.despesa_sem_contrato (id) ON DELETE CASCADE,
    centro_custo_id  BIGINT NOT NULL REFERENCES contratos.item_apoio (id),
    PRIMARY KEY (despesa_id, centro_custo_id)
);

-- Empenho e anexo passam a pertencer a um contrato OU a uma despesa sem contrato.
ALTER TABLE contratos.empenho ALTER COLUMN contrato_id DROP NOT NULL;
ALTER TABLE contratos.empenho ADD COLUMN despesa_id BIGINT REFERENCES contratos.despesa_sem_contrato (id);
ALTER TABLE contratos.empenho ADD CONSTRAINT ck_empenho_origem CHECK ((contrato_id IS NULL) <> (despesa_id IS NULL));
CREATE INDEX ix_empenho_despesa ON contratos.empenho (despesa_id);

ALTER TABLE contratos.anexo ALTER COLUMN contrato_id DROP NOT NULL;
ALTER TABLE contratos.anexo ADD COLUMN despesa_id BIGINT REFERENCES contratos.despesa_sem_contrato (id);
ALTER TABLE contratos.anexo ADD CONSTRAINT ck_anexo_origem CHECK ((contrato_id IS NULL) <> (despesa_id IS NULL));
CREATE INDEX ix_anexo_despesa ON contratos.anexo (despesa_id);

-- Classificações usadas nas despesas sem contrato do sistema atual que ainda não estavam na lista.
INSERT INTO contratos.item_apoio (tipo, descricao, criado_por)
SELECT 'CLASSIFICACAO', d.descricao, 'carga-inicial'
FROM (VALUES ('Adiantamentos'), ('Auxílio Alimentação'), ('Auxílio Transporte'), ('Condomínios'),
             ('Convênio OAB'), ('Diárias'), ('Folha de Pessoal'), ('Materiais de consumo em geral'),
             ('Obras e Reformas'), ('Parcerias 2º Setor'), ('Parcerias Primeiro Setor'), ('Parcerias Terceiro Setor'),
             ('Perito Judicial'), ('Peritos - Outros'), ('Reembolso e Restituição'), ('Reembolso TJ'),
             ('Serviços em Geral'), ('Taxa Administrativa - SPPREV'), ('Transporte Reembolso'),
             ('Utilidade Pública')) AS d (descricao)
WHERE NOT EXISTS (SELECT 1 FROM contratos.item_apoio i WHERE i.tipo = 'CLASSIFICACAO' AND i.descricao = d.descricao);
