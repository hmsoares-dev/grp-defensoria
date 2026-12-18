-- Módulo de Contratos, etapa 1 (pedido de Henrique, 18/12/2026): fornecedores, tabelas de apoio,
-- contrato (dados principais, fornecedores, centros de custo), gestores/fiscais e anexos.
-- Aditivos/reajustes (etapa 2) e empenho/pagamento (etapa 3) virão depois.
-- Campos tirados do sistema atual (/despesa/contrato).

CREATE SCHEMA IF NOT EXISTS contratos;

-- Fornecedor: pessoa jurídica (CNPJ) ou física (CPF)
CREATE TABLE contratos.fornecedor (
    id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    tipo_pessoa          VARCHAR(10)  NOT NULL CHECK (tipo_pessoa IN ('JURIDICA', 'FISICA')),
    documento            VARCHAR(14)  NOT NULL UNIQUE,
    nome                 VARCHAR(200) NOT NULL,
    nome_fantasia        VARCHAR(200),
    inscricao_estadual   VARCHAR(30),
    inscricao_municipal  VARCHAR(30),
    email                VARCHAR(150),
    telefone             VARCHAR(30),
    cep                  VARCHAR(8),
    logradouro           VARCHAR(200),
    numero               VARCHAR(20),
    complemento          VARCHAR(100),
    bairro               VARCHAR(100),
    municipio            VARCHAR(100),
    uf                   VARCHAR(2),
    ativo                BOOLEAN      NOT NULL DEFAULT TRUE,
    criado_em            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    criado_por           VARCHAR(100) NOT NULL,
    alterado_em          TIMESTAMPTZ,
    alterado_por         VARCHAR(100),
    versao               BIGINT       NOT NULL DEFAULT 0
);

-- Tabelas de apoio do contrato (listas que o Gestor/Administrador mantém pela tela)
CREATE TABLE contratos.item_apoio (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    tipo          VARCHAR(30)  NOT NULL CHECK (tipo IN ('CLASSIFICACAO', 'MODALIDADE', 'FUNDAMENTACAO',
                                                       'DISPOSITIVO_LEGAL', 'CENTRO_CUSTO', 'MODALIDADE_GARANTIA',
                                                       'INDICE_REAJUSTE', 'TIPO_ANEXO')),
    descricao     VARCHAR(300) NOT NULL,
    ativo         BOOLEAN      NOT NULL DEFAULT TRUE,
    criado_em     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    criado_por    VARCHAR(100) NOT NULL,
    alterado_em   TIMESTAMPTZ,
    alterado_por  VARCHAR(100),
    versao        BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT uk_item_apoio UNIQUE (tipo, descricao)
);

CREATE TABLE contratos.contrato (
    id                          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    unidade_gestora_id          BIGINT        NOT NULL REFERENCES comum.unidade_gestora (id),
    numero                      INTEGER       NOT NULL CHECK (numero > 0),
    ano                         SMALLINT      NOT NULL,
    processo_administrativo     VARCHAR(30)   NOT NULL,
    processo_piloto             VARCHAR(30),
    processo_pagamento          VARCHAR(30),
    situacao                    VARCHAR(30)   NOT NULL CHECK (situacao IN ('AGUARDANDO_ORDEM_SERVICO', 'EM_EXECUCAO',
                                                  'ENCERRADO', 'ENCERRADO_COM_SANCIONATORIO', 'RESCINDIDO')),
    objeto                      VARCHAR(2000) NOT NULL,
    justificativa               VARCHAR(2000),
    natureza_despesa_id         BIGINT,       -- orcamento.classificacao_despesa (tipo NATUREZA), lida pela API do módulo
    classificacao_id            BIGINT        REFERENCES contratos.item_apoio (id),
    rateio_centros_custo        BOOLEAN       NOT NULL DEFAULT FALSE,
    forma_contratacao           VARCHAR(30)   NOT NULL CHECK (forma_contratacao IN ('LICITACAO', 'DISPENSA_INEXIGIBILIDADE')),
    modalidade_id               BIGINT        REFERENCES contratos.item_apoio (id),
    numero_licitacao            VARCHAR(30),
    fundamentacao_id            BIGINT        REFERENCES contratos.item_apoio (id),
    dispositivo_legal_id        BIGINT        REFERENCES contratos.item_apoio (id),
    valor_original              NUMERIC(15,2) NOT NULL CHECK (valor_original >= 0),
    assinado_por                VARCHAR(200),
    data_assinatura             DATE,
    data_publicacao             DATE,
    data_inicio_vigencia        DATE          NOT NULL,
    data_ordem_servico          DATE,
    prazo_vigencia              INTEGER       NOT NULL CHECK (prazo_vigencia > 0),
    unidade_prazo               VARCHAR(10)   NOT NULL CHECK (unidade_prazo IN ('DIAS', 'MESES')),
    data_final                  DATE          NOT NULL,
    com_reajuste                BOOLEAN       NOT NULL DEFAULT FALSE,
    indice_reajuste_id          BIGINT        REFERENCES contratos.item_apoio (id),
    mes_reajuste                SMALLINT      CHECK (mes_reajuste BETWEEN 1 AND 12),
    data_reajuste               DATE,
    com_garantia                BOOLEAN       NOT NULL DEFAULT FALSE,
    garantia_percentual         NUMERIC(5,2)  CHECK (garantia_percentual > 0 AND garantia_percentual <= 100),
    garantia_modalidade_id      BIGINT        REFERENCES contratos.item_apoio (id),
    garantia_data_recebimento   DATE,
    garantia_data_devolucao     DATE,
    criado_em                   TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por                  VARCHAR(100)  NOT NULL,
    alterado_em                 TIMESTAMPTZ,
    alterado_por                VARCHAR(100),
    versao                      BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT uk_contrato_numero UNIQUE (unidade_gestora_id, numero, ano)
);

CREATE INDEX ix_contrato_data_final ON contratos.contrato (data_final);

-- Um contrato pode ter mais de um fornecedor (ex.: locação com dois proprietários)
CREATE TABLE contratos.contrato_fornecedor (
    contrato_id    BIGINT NOT NULL REFERENCES contratos.contrato (id) ON DELETE CASCADE,
    fornecedor_id  BIGINT NOT NULL REFERENCES contratos.fornecedor (id),
    PRIMARY KEY (contrato_id, fornecedor_id)
);

CREATE TABLE contratos.contrato_centro_custo (
    contrato_id      BIGINT NOT NULL REFERENCES contratos.contrato (id) ON DELETE CASCADE,
    centro_custo_id  BIGINT NOT NULL REFERENCES contratos.item_apoio (id),
    PRIMARY KEY (contrato_id, centro_custo_id)
);

-- Gestores e fiscais do contrato
CREATE TABLE contratos.responsavel (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    contrato_id       BIGINT       NOT NULL REFERENCES contratos.contrato (id),
    papel             VARCHAR(10)  NOT NULL CHECK (papel IN ('GESTOR', 'FISCAL')),
    nome              VARCHAR(200) NOT NULL,
    identificacao     VARCHAR(50),  -- matrícula ou login do servidor
    centro_custo_id   BIGINT       REFERENCES contratos.item_apoio (id),
    data_publicacao   DATE,
    data_fim          DATE,
    criado_em         TIMESTAMPTZ  NOT NULL DEFAULT now(),
    criado_por        VARCHAR(100) NOT NULL,
    alterado_em       TIMESTAMPTZ,
    alterado_por      VARCHAR(100),
    versao            BIGINT       NOT NULL DEFAULT 0
);

CREATE INDEX ix_responsavel_contrato ON contratos.responsavel (contrato_id);

-- Anexos: o arquivo fica no banco; anexo não se apaga, só é desativado (com quem e quando)
CREATE TABLE contratos.anexo (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    contrato_id      BIGINT       NOT NULL REFERENCES contratos.contrato (id),
    titulo           VARCHAR(200) NOT NULL,
    tipo_anexo_id    BIGINT       NOT NULL REFERENCES contratos.item_apoio (id),
    nome_arquivo     VARCHAR(255) NOT NULL,
    tipo_conteudo    VARCHAR(100) NOT NULL,
    tamanho          BIGINT       NOT NULL,
    conteudo         BYTEA        NOT NULL,
    ativo            BOOLEAN      NOT NULL DEFAULT TRUE,
    desativado_em    TIMESTAMPTZ,
    desativado_por   VARCHAR(100),
    criado_em        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    criado_por       VARCHAR(100) NOT NULL,
    alterado_em      TIMESTAMPTZ,
    alterado_por     VARCHAR(100),
    versao           BIGINT       NOT NULL DEFAULT 0
);

CREATE INDEX ix_anexo_contrato ON contratos.anexo (contrato_id);

-- Carga inicial das tabelas de apoio com as opções do sistema atual.
-- Centros de custo não têm carga (cadastrar pela tela).
INSERT INTO contratos.item_apoio (tipo, descricao, criado_por) VALUES
    ('CLASSIFICACAO', 'Cartão Combustível', 'carga-inicial'),
    ('CLASSIFICACAO', 'Contratos - Outros', 'carga-inicial'),
    ('CLASSIFICACAO', 'Correios', 'carga-inicial'),
    ('CLASSIFICACAO', 'CTI', 'carga-inicial'),
    ('CLASSIFICACAO', 'Equipamentos e Material Permanente', 'carga-inicial'),
    ('CLASSIFICACAO', 'Estagiários em geral', 'carga-inicial'),
    ('CLASSIFICACAO', 'Limpeza', 'carga-inicial'),
    ('CLASSIFICACAO', 'Locação de Imóveis', 'carga-inicial'),
    ('CLASSIFICACAO', 'Locação de Veículos', 'carga-inicial'),
    ('CLASSIFICACAO', 'Manutenção (contrato) em geral', 'carga-inicial'),
    ('CLASSIFICACAO', 'Seguros em geral', 'carga-inicial'),
    ('CLASSIFICACAO', 'Teleatendimento e Teleagendamento', 'carga-inicial'),
    ('CLASSIFICACAO', 'Vigilância', 'carga-inicial'),
    ('MODALIDADE', 'Concorrência', 'carga-inicial'),
    ('MODALIDADE', 'Convite', 'carga-inicial'),
    ('MODALIDADE', 'Dispensa', 'carga-inicial'),
    ('MODALIDADE', 'Dispensa - NE', 'carga-inicial'),
    ('MODALIDADE', 'Inexigibilidade', 'carga-inicial'),
    ('MODALIDADE', 'Inexigibilidade - NE', 'carga-inicial'),
    ('MODALIDADE', 'Pregão Eletrônico', 'carga-inicial'),
    ('MODALIDADE', 'Pregão Presencial', 'carga-inicial'),
    ('MODALIDADE', 'Tomada de Preços', 'carga-inicial'),
    ('FUNDAMENTACAO', 'Acesso a Plataforma', 'carga-inicial'),
    ('FUNDAMENTACAO', 'Aquisição de produtos de certificação digital', 'carga-inicial'),
    ('FUNDAMENTACAO', 'Atendimento de telefone', 'carga-inicial'),
    ('FUNDAMENTACAO', 'Dispensa - artigo 24, inciso VIII', 'carga-inicial'),
    ('FUNDAMENTACAO', 'Dispensa - artigo 24, inciso X', 'carga-inicial'),
    ('FUNDAMENTACAO', 'Dispensa - artigo 24, inciso XIII', 'carga-inicial'),
    ('FUNDAMENTACAO', 'Dispensa - artigo 24, inciso XV', 'carga-inicial'),
    ('FUNDAMENTACAO', 'Dispensa - artigo 24, inciso XVI', 'carga-inicial'),
    ('FUNDAMENTACAO', 'Estágio', 'carga-inicial'),
    ('FUNDAMENTACAO', 'Indicação de profissionais', 'carga-inicial'),
    ('FUNDAMENTACAO', 'Inexigibilidade - art. 25, caput', 'carga-inicial'),
    ('FUNDAMENTACAO', 'Inexigibilidade - art. 25, I e II', 'carga-inicial'),
    ('DISPOSITIVO_LEGAL', 'Dispensa - artigo 75, I, Lei 14.133/2021', 'carga-inicial'),
    ('DISPOSITIVO_LEGAL', 'Dispensa - artigo 75, II, Lei 14.133/2021', 'carga-inicial'),
    ('DISPOSITIVO_LEGAL', 'Dispensa - artigo 75, III, Lei 14.133/2021', 'carga-inicial'),
    ('DISPOSITIVO_LEGAL', 'Dispensa - artigo 75, VIII, Lei 14.133/2021', 'carga-inicial'),
    ('DISPOSITIVO_LEGAL', 'Dispensa - artigo 75, IX, Lei 14.133/2021', 'carga-inicial'),
    ('DISPOSITIVO_LEGAL', 'Dispensa - artigo 75, XIV, Lei 14.133/2021', 'carga-inicial'),
    ('DISPOSITIVO_LEGAL', 'Dispensa - artigo 75, XV, Lei 14.133/2021', 'carga-inicial'),
    ('DISPOSITIVO_LEGAL', 'Inexigibilidade - artigo 74, Lei 14.133/2021', 'carga-inicial'),
    ('DISPOSITIVO_LEGAL', 'Dispensa - Lei 8.666/93 - artigo 24, inciso I', 'carga-inicial'),
    ('DISPOSITIVO_LEGAL', 'Dispensa - Lei 8.666/93 - artigo 24, inciso II', 'carga-inicial'),
    ('DISPOSITIVO_LEGAL', 'Dispensa - Lei 8.666/93 - artigo 24, inciso VIII', 'carga-inicial'),
    ('DISPOSITIVO_LEGAL', 'Dispensa - Lei 8.666/93 - artigo 24, inciso X', 'carga-inicial'),
    ('DISPOSITIVO_LEGAL', 'Dispensa - Lei 8.666/93 - artigo 24, inciso XIII', 'carga-inicial'),
    ('MODALIDADE_GARANTIA', 'Caução em dinheiro (Gare)', 'carga-inicial'),
    ('MODALIDADE_GARANTIA', 'Caução em título da dívida pública (Gare)', 'carga-inicial'),
    ('MODALIDADE_GARANTIA', 'Fiança bancária', 'carga-inicial'),
    ('MODALIDADE_GARANTIA', 'Seguro garantia', 'carga-inicial'),
    ('INDICE_REAJUSTE', 'IGP-M/FGV', 'carga-inicial'),
    ('INDICE_REAJUSTE', 'IPCA/IBGE', 'carga-inicial'),
    ('INDICE_REAJUSTE', 'IPC/FIPE', 'carga-inicial'),
    ('TIPO_ANEXO', 'Contrato assinado', 'carga-inicial'),
    ('TIPO_ANEXO', 'Autorização de reserva', 'carga-inicial'),
    ('TIPO_ANEXO', 'Certidões', 'carga-inicial'),
    ('TIPO_ANEXO', 'Demonstrativo de reajuste', 'carga-inicial'),
    ('TIPO_ANEXO', 'Edital de licitação', 'carga-inicial'),
    ('TIPO_ANEXO', 'Íntegra do processo', 'carga-inicial'),
    ('TIPO_ANEXO', 'Nota de anulação de empenho', 'carga-inicial'),
    ('TIPO_ANEXO', 'Nota de empenho', 'carga-inicial'),
    ('TIPO_ANEXO', 'Nota de empenho do aditivo', 'carga-inicial'),
    ('TIPO_ANEXO', 'Nota de reforço do empenho', 'carga-inicial'),
    ('TIPO_ANEXO', 'Ordem de serviços', 'carga-inicial'),
    ('TIPO_ANEXO', 'Plano de trabalho', 'carga-inicial'),
    ('TIPO_ANEXO', 'Publicação no DOE', 'carga-inicial'),
    ('TIPO_ANEXO', 'Outros', 'carga-inicial');
