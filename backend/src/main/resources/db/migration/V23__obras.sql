-- Módulo de Obras (pedido de Henrique, 20/12/2026), etapas 1 e 2: cadastro da obra no padrão do TCE-SP
-- e atualização semestral, com os arquivos da Nova Fase IV do Audesp (JSON).
-- Campos e listas: planilha "Novo Modelo da Fase IV", versão 2026_v05 (TCE-SP, 26/11/2026),
-- documentos "Ajuste", "Dados Adicionais de Obras e Serviços de Engenharia", "Atualização Semestral de Obras"
-- e "Empenho de Contrato".

CREATE SCHEMA IF NOT EXISTS obras;

-- Códigos do Audesp de cada UG ("Municípios e Entidades AUDESP"), usados no cabeçalho de todo arquivo enviado
ALTER TABLE comum.unidade_gestora ADD COLUMN audesp_municipio INTEGER CHECK (audesp_municipio BETWEEN 1 AND 9999);
ALTER TABLE comum.unidade_gestora ADD COLUMN audesp_entidade INTEGER CHECK (audesp_entidade BETWEEN 1 AND 99999);

-- A obra (ou serviço de engenharia) é sempre ligada a um contrato do módulo Contratos.
-- Aqui ficam só os dados que o contrato não tem: os do TCE-SP e os da obra.
CREATE TABLE obras.obra (
    id                            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    contrato_id                   BIGINT        NOT NULL UNIQUE REFERENCES contratos.contrato (id),
    nome                          VARCHAR(200)  NOT NULL,
    -- Ajuste (contrato) no Audesp
    categoria                     SMALLINT      NOT NULL CHECK (categoria IN (7, 9)),     -- 7 Obras, 9 Serviços de Engenharia
    tipo_objeto                   SMALLINT      NOT NULL DEFAULT 19 CHECK (tipo_objeto IN (18, 19)),
    tipo_contrato                 SMALLINT      NOT NULL DEFAULT 1 CHECK (tipo_contrato IN (1, 2, 3, 4, 5, 7, 8, 12)),
    codigo_contrato_audesp        VARCHAR(25),
    codigo_edital_audesp          VARCHAR(25),
    itens_licitacao               VARCHAR(500),  -- números dos itens da licitação, separados por vírgula
    numero_parcelas               INTEGER       CHECK (numero_parcelas > 0),
    valor_parcela                 NUMERIC(19,4) CHECK (valor_parcela > 0),
    subcontratada_tipo_pessoa     VARCHAR(2)    CHECK (subcontratada_tipo_pessoa IN ('PJ', 'PF', 'PE')),
    subcontratada_documento       VARCHAR(50),
    subcontratada_nome            VARCHAR(100),
    fonte_recurso_audesp          SMALLINT,
    -- Dados Adicionais de Obras e Serviços de Engenharia
    area_atuacao                  SMALLINT      CHECK (area_atuacao BETWEEN 1 AND 14),
    tipo_obra_servico             SMALLINT      NOT NULL,
    regime_execucao               SMALLINT      NOT NULL CHECK (regime_execucao BETWEEN 1 AND 10),
    remanescente                  BOOLEAN       NOT NULL DEFAULT FALSE,
    codigo_edital_remanescente    VARCHAR(25),
    licenca_ambiental             BOOLEAN       NOT NULL DEFAULT FALSE,
    -- Controle interno
    data_inicio_obra              DATE,
    prazo_execucao_dias           INTEGER       CHECK (prazo_execucao_dias > 0),
    responsavel_tecnico           VARCHAR(200),
    art_rrt                       VARCHAR(50),
    observacao                    VARCHAR(2000),
    criado_em                     TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por                    VARCHAR(100)  NOT NULL,
    alterado_em                   TIMESTAMPTZ,
    alterado_por                  VARCHAR(100),
    versao                        BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT ck_obra_remanescente CHECK (NOT remanescente OR codigo_edital_remanescente IS NOT NULL)
);

-- Locais da obra (o Audesp pede ao menos um, com latitude e longitude)
CREATE TABLE obras.endereco (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    obra_id             BIGINT        NOT NULL REFERENCES obras.obra (id) ON DELETE CASCADE,
    ordem               SMALLINT      NOT NULL,
    municipio_audesp    INTEGER       NOT NULL CHECK (municipio_audesp BETWEEN 1 AND 9999),
    municipio_nome      VARCHAR(100),
    descricao           VARCHAR(300)  NOT NULL,
    latitude            NUMERIC(9,6)  NOT NULL CHECK (latitude BETWEEN -90 AND 90),
    longitude           NUMERIC(9,6)  NOT NULL CHECK (longitude BETWEEN -180 AND 180)
);
CREATE INDEX ix_endereco_obra ON obras.endereco (obra_id);

-- Licenças ambientais (o Audesp só pergunta se existe; número e datas ficam para controle interno)
CREATE TABLE obras.licenca_ambiental (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    obra_id         BIGINT        NOT NULL REFERENCES obras.obra (id) ON DELETE CASCADE,
    tipo            VARCHAR(100)  NOT NULL,
    numero          VARCHAR(50)   NOT NULL,
    data_emissao    DATE          NOT NULL,
    data_validade   DATE
);
CREATE INDEX ix_licenca_obra ON obras.licenca_ambiental (obra_id);

-- Histórico de situações da obra (códigos do domínio "Situação da Obra" do Audesp)
CREATE TABLE obras.situacao (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    obra_id           BIGINT        NOT NULL REFERENCES obras.obra (id) ON DELETE CASCADE,
    codigo            SMALLINT      NOT NULL CHECK (codigo IN (10, 20, 30, 31, 32, 33, 34, 35, 36, 37, 38, 39, 40, 41,
                                                               42, 43, 49, 90, 91, 92, 93)),
    data_situacao     DATE          NOT NULL,
    data_paralisacao  DATE,
    motivo            VARCHAR(2000),
    criado_em         TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por        VARCHAR(100)  NOT NULL,
    alterado_em       TIMESTAMPTZ,
    alterado_por      VARCHAR(100),
    versao            BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT ck_situacao_paralisacao CHECK ((codigo BETWEEN 30 AND 49) = (data_paralisacao IS NOT NULL)),
    CONSTRAINT ck_situacao_motivo CHECK (codigo <> 49 OR motivo IS NOT NULL)
);
CREATE INDEX ix_situacao_obra ON obras.situacao (obra_id, data_situacao);

-- Envios ao Audesp registrados no GRP: o arquivo enviado e o protocolo devolvido pelo TCE-SP.
-- Gerar de novo um documento já enviado marca o arquivo como retificação.
CREATE TABLE obras.envio_audesp (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    obra_id       BIGINT        NOT NULL REFERENCES obras.obra (id) ON DELETE CASCADE,
    documento     VARCHAR(30)   NOT NULL CHECK (documento IN ('AJUSTE', 'DADOS_ADICIONAIS', 'ATUALIZACAO_SEMESTRAL',
                                                              'EMPENHO')),
    referencia    VARCHAR(30)   NOT NULL DEFAULT '',  -- semestre (AAAA-06 / AAAA-12) ou id do empenho
    retificacao   BOOLEAN       NOT NULL,
    conteudo      TEXT          NOT NULL,
    protocolo     VARCHAR(60),
    data_envio    DATE          NOT NULL,
    criado_em     TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por    VARCHAR(100)  NOT NULL,
    alterado_em   TIMESTAMPTZ,
    alterado_por  VARCHAR(100),
    versao        BIGINT        NOT NULL DEFAULT 0
);
CREATE INDEX ix_envio_obra ON obras.envio_audesp (obra_id, documento, referencia);
