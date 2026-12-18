-- Módulo de Ata de Registro de Preço (ARP), pedido de Henrique em 18/12/2026.
-- Campos tirados do sistema atual (/despesa/registroPreco): abas Registro de Preço, Item Siafisico,
-- Contrato, Consumo (pedidos) e Anexos. Fornecedores e listas de apoio são os mesmos de Contratos.

-- Nova lista de apoio: unidade de fornecimento do item (UNIDADE, CAIXA, PACOTE...)
ALTER TABLE contratos.item_apoio DROP CONSTRAINT item_apoio_tipo_check;
ALTER TABLE contratos.item_apoio ADD CONSTRAINT item_apoio_tipo_check
    CHECK (tipo IN ('CLASSIFICACAO', 'MODALIDADE', 'FUNDAMENTACAO', 'DISPOSITIVO_LEGAL', 'CENTRO_CUSTO',
                    'MODALIDADE_GARANTIA', 'INDICE_REAJUSTE', 'TIPO_ANEXO', 'TIPO_ADITIVO',
                    'UNIDADE_FORNECIMENTO'));

INSERT INTO contratos.item_apoio (tipo, descricao, criado_por) VALUES
    ('UNIDADE_FORNECIMENTO', 'UNIDADE', 'carga-inicial'),
    ('UNIDADE_FORNECIMENTO', 'CAIXA', 'carga-inicial'),
    ('UNIDADE_FORNECIMENTO', 'PACOTE', 'carga-inicial'),
    ('UNIDADE_FORNECIMENTO', 'RESMA', 'carga-inicial'),
    ('UNIDADE_FORNECIMENTO', 'PEÇA', 'carga-inicial'),
    ('UNIDADE_FORNECIMENTO', 'JOGO', 'carga-inicial'),
    ('UNIDADE_FORNECIMENTO', 'LITRO', 'carga-inicial'),
    ('UNIDADE_FORNECIMENTO', 'QUILOGRAMA', 'carga-inicial'),
    ('UNIDADE_FORNECIMENTO', 'METRO', 'carga-inicial'),
    ('UNIDADE_FORNECIMENTO', 'METRO QUADRADO', 'carga-inicial'),
    ('UNIDADE_FORNECIMENTO', 'SERVIÇO', 'carga-inicial'),
    ('UNIDADE_FORNECIMENTO', 'MÊS', 'carga-inicial'),
    ('UNIDADE_FORNECIMENTO', 'HORA', 'carga-inicial'),
    ('UNIDADE_FORNECIMENTO', 'DIÁRIA', 'carga-inicial');

CREATE TABLE contratos.ata_registro_preco (
    id                          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    unidade_gestora_id          BIGINT        NOT NULL REFERENCES comum.unidade_gestora (id),
    numero                      INTEGER       NOT NULL CHECK (numero > 0),
    ano                         SMALLINT      NOT NULL,
    processo_administrativo     VARCHAR(30)   NOT NULL,
    tipo                        VARCHAR(15)   NOT NULL CHECK (tipo IN ('FORNECIMENTO', 'SERVICO')),
    situacao                    VARCHAR(15)   NOT NULL CHECK (situacao IN ('EM_EXECUCAO', 'ENCERRADA')),
    estrutura_gestora           VARCHAR(200),
    objeto                      VARCHAR(2000) NOT NULL,
    justificativa               VARCHAR(2000),
    fundamentacao_id            BIGINT        REFERENCES contratos.item_apoio (id),
    forma_contratacao           VARCHAR(30)   NOT NULL CHECK (forma_contratacao IN ('LICITACAO', 'DISPENSA_INEXIGIBILIDADE')),
    modalidade_id               BIGINT        REFERENCES contratos.item_apoio (id),
    numero_licitacao            VARCHAR(30),
    dispositivo_legal_id        BIGINT        REFERENCES contratos.item_apoio (id),
    data_assinatura             DATE,
    data_publicacao             DATE,
    data_inicio_vigencia        DATE          NOT NULL,
    prazo_vigencia              INTEGER       NOT NULL CHECK (prazo_vigencia > 0),
    unidade_prazo               VARCHAR(10)   NOT NULL CHECK (unidade_prazo IN ('DIAS', 'MESES')),
    data_final                  DATE          NOT NULL,
    criado_em                   TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por                  VARCHAR(100)  NOT NULL,
    alterado_em                 TIMESTAMPTZ,
    alterado_por                VARCHAR(100),
    versao                      BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT uk_ata_numero UNIQUE (unidade_gestora_id, numero, ano)
);

CREATE INDEX ix_ata_data_final ON contratos.ata_registro_preco (data_final);

-- Uma ARP pode ter vários fornecedores (cada um com os seus itens)
CREATE TABLE contratos.ata_fornecedor (
    ata_id         BIGINT NOT NULL REFERENCES contratos.ata_registro_preco (id) ON DELETE CASCADE,
    fornecedor_id  BIGINT NOT NULL REFERENCES contratos.fornecedor (id),
    PRIMARY KEY (ata_id, fornecedor_id)
);

-- Itens registrados (aba "Item Siafisico"): código do catálogo, quantidade e preço registrados
CREATE TABLE contratos.item_ata (
    id                       BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    ata_id                   BIGINT        NOT NULL REFERENCES contratos.ata_registro_preco (id),
    fornecedor_id            BIGINT        NOT NULL REFERENCES contratos.fornecedor (id),
    codigo_siafisico         VARCHAR(20)   NOT NULL,
    descricao                VARCHAR(300)  NOT NULL,
    especificacao            VARCHAR(4000) NOT NULL,
    unidade_fornecimento_id  BIGINT        NOT NULL REFERENCES contratos.item_apoio (id),
    marca                    VARCHAR(200),
    quantidade               NUMERIC(15,3) NOT NULL CHECK (quantidade > 0),
    valor_unitario           NUMERIC(15,4) NOT NULL CHECK (valor_unitario > 0),
    criado_em                TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por               VARCHAR(100)  NOT NULL,
    alterado_em              TIMESTAMPTZ,
    alterado_por             VARCHAR(100),
    versao                   BIGINT        NOT NULL DEFAULT 0
);

CREATE INDEX ix_item_ata_ata ON contratos.item_ata (ata_id);

-- Consumo: pedidos feitos à ARP (cada pedido baixa o saldo dos itens)
CREATE TABLE contratos.pedido_ata (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    ata_id           BIGINT        NOT NULL REFERENCES contratos.ata_registro_preco (id),
    fornecedor_id    BIGINT        NOT NULL REFERENCES contratos.fornecedor (id),
    data_pedido      DATE          NOT NULL,
    nota_empenho     VARCHAR(30),
    observacao       VARCHAR(2000),
    criado_em        TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por       VARCHAR(100)  NOT NULL,
    alterado_em      TIMESTAMPTZ,
    alterado_por     VARCHAR(100),
    versao           BIGINT        NOT NULL DEFAULT 0
);

CREATE INDEX ix_pedido_ata_ata ON contratos.pedido_ata (ata_id);

CREATE TABLE contratos.pedido_ata_item (
    pedido_id        BIGINT        NOT NULL REFERENCES contratos.pedido_ata (id) ON DELETE CASCADE,
    item_ata_id      BIGINT        NOT NULL REFERENCES contratos.item_ata (id),
    quantidade       NUMERIC(15,3) NOT NULL CHECK (quantidade > 0),
    valor_unitario   NUMERIC(15,4) NOT NULL CHECK (valor_unitario > 0),
    PRIMARY KEY (pedido_id, item_ata_id)
);

CREATE INDEX ix_pedido_ata_item_item ON contratos.pedido_ata_item (item_ata_id);

-- Contratos assinados a partir da ARP (aba "Contrato"); um contrato vem de no máximo uma ARP
CREATE TABLE contratos.ata_contrato (
    ata_id       BIGINT NOT NULL REFERENCES contratos.ata_registro_preco (id),
    contrato_id  BIGINT NOT NULL UNIQUE REFERENCES contratos.contrato (id),
    PRIMARY KEY (ata_id, contrato_id)
);

-- Anexos: a mesma tabela dos contratos passa a guardar também os da ARP
ALTER TABLE contratos.anexo ADD COLUMN ata_id BIGINT REFERENCES contratos.ata_registro_preco (id);
-- Um anexo tem um só dono: contrato, despesa sem contrato (V16) ou ARP
ALTER TABLE contratos.anexo DROP CONSTRAINT ck_anexo_origem;
ALTER TABLE contratos.anexo ADD CONSTRAINT ck_anexo_dono CHECK (
    (CASE WHEN contrato_id IS NULL THEN 0 ELSE 1 END)
  + (CASE WHEN despesa_id IS NULL THEN 0 ELSE 1 END)
  + (CASE WHEN ata_id IS NULL THEN 0 ELSE 1 END) = 1);
CREATE INDEX ix_anexo_ata ON contratos.anexo (ata_id);

-- Tipos de anexo usados nas ARPs do sistema atual
INSERT INTO contratos.item_apoio (tipo, descricao, criado_por)
SELECT 'TIPO_ANEXO', d, 'carga-inicial'
FROM (VALUES ('Ata de Registro de Preço assinada'), ('Termo de referência'), ('Publicação no DOE')) AS v(d)
WHERE NOT EXISTS (SELECT 1 FROM contratos.item_apoio i WHERE i.tipo = 'TIPO_ANEXO' AND lower(i.descricao) = lower(v.d));
