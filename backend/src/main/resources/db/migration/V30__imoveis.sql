-- Módulo de Gestão de Imóveis, Locações e Utilidades (pedido de Henrique, 20/12/2026).
-- Cada imóvel é uma Unidade física da Defensoria (própria, cedida ou alugada), agrupada por regional.
-- Liga-se aos contratos (locação e demais) e às obras; guarda vistorias, AVCB/alvarás, contas de consumo
-- (água, energia, condomínio, telecom) com as faturas mensais e os gastos de implantação/adaptação,
-- para saber quanto custa cada Unidade e o seu histórico.
CREATE SCHEMA IF NOT EXISTS imoveis;

-- Tabelas de apoio do módulo (ficam no módulo Tabelas): regionais, características do imóvel,
-- categorias de gasto, tipos de documento (AVCB, alvarás...), tipos de conta de consumo e tipos de contrato.
CREATE TABLE imoveis.item_apoio (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    tipo            VARCHAR(30)   NOT NULL CHECK (tipo IN ('REGIONAL', 'CARACTERISTICA', 'CATEGORIA_GASTO',
                                                    'TIPO_DOCUMENTO', 'TIPO_SERVICO', 'TIPO_CONTRATO')),
    codigo          VARCHAR(30),
    descricao       VARCHAR(150)  NOT NULL,
    -- só nas características: como a resposta é digitada
    tipo_resposta   VARCHAR(10)   CHECK (tipo_resposta IN ('SIM_NAO', 'NUMERO', 'TEXTO')),
    -- características numéricas (m², unidades) e contas de consumo (kWh, m³)
    unidade_medida  VARCHAR(20),
    ativo           BOOLEAN       NOT NULL DEFAULT TRUE,
    criado_em       TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por      VARCHAR(100)  NOT NULL,
    alterado_em     TIMESTAMPTZ,
    alterado_por    VARCHAR(100),
    versao          BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT ck_item_apoio_resposta CHECK ((tipo = 'CARACTERISTICA') = (tipo_resposta IS NOT NULL))
);
CREATE UNIQUE INDEX ux_item_apoio_imoveis ON imoveis.item_apoio (tipo, lower(descricao));
CREATE UNIQUE INDEX ux_item_apoio_imoveis_codigo ON imoveis.item_apoio (tipo, codigo) WHERE codigo IS NOT NULL;
COMMENT ON COLUMN imoveis.item_apoio.codigo IS 'Código fixo usado pelo sistema (ex.: LOCACAO, AVCB); opcional';

INSERT INTO imoveis.item_apoio (tipo, codigo, descricao, tipo_resposta, unidade_medida, criado_por) VALUES
    ('TIPO_CONTRATO', 'LOCACAO', 'Locação do imóvel', NULL, NULL, 'carga-inicial'),
    ('TIPO_CONTRATO', NULL, 'Condomínio', NULL, NULL, 'carga-inicial'),
    ('TIPO_CONTRATO', NULL, 'Limpeza e conservação', NULL, NULL, 'carga-inicial'),
    ('TIPO_CONTRATO', NULL, 'Vigilância e portaria', NULL, NULL, 'carga-inicial'),
    ('TIPO_CONTRATO', NULL, 'Manutenção predial', NULL, NULL, 'carga-inicial'),
    ('TIPO_CONTRATO', NULL, 'Manutenção de elevadores', NULL, NULL, 'carga-inicial'),
    ('TIPO_CONTRATO', NULL, 'Manutenção de ar-condicionado', NULL, NULL, 'carga-inicial'),
    ('TIPO_CONTRATO', NULL, 'Telecomunicações e internet', NULL, NULL, 'carga-inicial'),
    ('TIPO_CONTRATO', NULL, 'Outros serviços', NULL, NULL, 'carga-inicial'),

    ('TIPO_SERVICO', 'AGUA', 'Água e esgoto', NULL, 'm³', 'carga-inicial'),
    ('TIPO_SERVICO', 'ENERGIA', 'Energia elétrica', NULL, 'kWh', 'carga-inicial'),
    ('TIPO_SERVICO', 'CONDOMINIO', 'Condomínio', NULL, NULL, 'carga-inicial'),
    ('TIPO_SERVICO', 'TELECOM', 'Telefone e internet', NULL, NULL, 'carga-inicial'),
    ('TIPO_SERVICO', 'GAS', 'Gás', NULL, 'm³', 'carga-inicial'),
    ('TIPO_SERVICO', 'IPTU', 'IPTU e taxas', NULL, NULL, 'carga-inicial'),

    ('TIPO_DOCUMENTO', 'AVCB', 'AVCB (Auto de Vistoria do Corpo de Bombeiros)', NULL, NULL, 'carga-inicial'),
    ('TIPO_DOCUMENTO', 'CLCB', 'CLCB (Certificado de Licença do Corpo de Bombeiros)', NULL, NULL, 'carga-inicial'),
    ('TIPO_DOCUMENTO', NULL, 'Alvará de funcionamento', NULL, NULL, 'carga-inicial'),
    ('TIPO_DOCUMENTO', NULL, 'Habite-se', NULL, NULL, 'carga-inicial'),
    ('TIPO_DOCUMENTO', NULL, 'Licença da Vigilância Sanitária', NULL, NULL, 'carga-inicial'),
    ('TIPO_DOCUMENTO', NULL, 'Laudo do SPDA (para-raios)', NULL, NULL, 'carga-inicial'),
    ('TIPO_DOCUMENTO', NULL, 'Laudo das instalações elétricas', NULL, NULL, 'carga-inicial'),
    ('TIPO_DOCUMENTO', NULL, 'Certificado de manutenção dos elevadores', NULL, NULL, 'carga-inicial'),
    ('TIPO_DOCUMENTO', NULL, 'Laudo de acessibilidade', NULL, NULL, 'carga-inicial'),

    ('CATEGORIA_GASTO', NULL, 'Construção ou aquisição', NULL, NULL, 'carga-inicial'),
    ('CATEGORIA_GASTO', NULL, 'Reforma e adaptação', NULL, NULL, 'carga-inicial'),
    ('CATEGORIA_GASTO', NULL, 'Mobiliário', NULL, NULL, 'carga-inicial'),
    ('CATEGORIA_GASTO', NULL, 'Rede lógica e elétrica', NULL, NULL, 'carga-inicial'),
    ('CATEGORIA_GASTO', NULL, 'Divisórias', NULL, NULL, 'carga-inicial'),
    ('CATEGORIA_GASTO', NULL, 'Placas externas (fachada)', NULL, NULL, 'carga-inicial'),
    ('CATEGORIA_GASTO', NULL, 'Sinalização interna', NULL, NULL, 'carga-inicial'),
    ('CATEGORIA_GASTO', NULL, 'Acessibilidade', NULL, NULL, 'carga-inicial'),
    ('CATEGORIA_GASTO', NULL, 'Climatização', NULL, NULL, 'carga-inicial'),
    ('CATEGORIA_GASTO', NULL, 'Segurança (CFTV, alarme, controle de acesso)', NULL, NULL, 'carga-inicial'),
    ('CATEGORIA_GASTO', NULL, 'Equipamentos', NULL, NULL, 'carga-inicial'),
    ('CATEGORIA_GASTO', NULL, 'Outros', NULL, NULL, 'carga-inicial'),

    ('CARACTERISTICA', NULL, 'Gerador de energia', 'SIM_NAO', NULL, 'carga-inicial'),
    ('CARACTERISTICA', NULL, 'Ar-condicionado central', 'SIM_NAO', NULL, 'carga-inicial'),
    ('CARACTERISTICA', NULL, 'Rampa ou plataforma de acesso', 'SIM_NAO', NULL, 'carga-inicial'),
    ('CARACTERISTICA', NULL, 'Banheiros acessíveis', 'NUMERO', 'banheiros', 'carga-inicial'),
    ('CARACTERISTICA', NULL, 'Salas de atendimento', 'NUMERO', 'salas', 'carga-inicial'),
    ('CARACTERISTICA', NULL, 'Auditório', 'SIM_NAO', NULL, 'carga-inicial'),
    ('CARACTERISTICA', NULL, 'CFTV (câmeras)', 'SIM_NAO', NULL, 'carga-inicial'),
    ('CARACTERISTICA', NULL, 'Padrão de energia', 'TEXTO', NULL, 'carga-inicial');

-- Imóvel = Unidade física da Defensoria
CREATE TABLE imoveis.imovel (
    id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    nome                   VARCHAR(150)  NOT NULL,
    sigla                  VARCHAR(20),
    regional_id            BIGINT        REFERENCES imoveis.item_apoio (id),
    ocupacao               VARCHAR(10)   NOT NULL CHECK (ocupacao IN ('PROPRIO', 'CEDIDO', 'ALUGADO')),
    ativo                  BOOLEAN       NOT NULL DEFAULT TRUE,
    -- endereço
    cep                    VARCHAR(9),
    logradouro             VARCHAR(200),
    numero                 VARCHAR(20),
    complemento            VARCHAR(100),
    bairro                 VARCHAR(100),
    municipio              VARCHAR(100)  NOT NULL,
    uf                     VARCHAR(2)    NOT NULL DEFAULT 'SP',
    -- registro e posse
    matricula              VARCHAR(50),
    cartorio               VARCHAR(150),
    inscricao_iptu         VARCHAR(50),
    proprietario           VARCHAR(200),  -- locador (alugado) ou órgão cedente (cedido)
    instrumento_cessao     VARCHAR(100),  -- termo de cessão/permissão de uso (cedido)
    cessao_fim             DATE,
    data_ocupacao          DATE,
    data_desocupacao       DATE,
    valor_imovel           NUMERIC(15,2) CHECK (valor_imovel >= 0),  -- aquisição ou avaliação (próprio)
    -- características físicas
    area_terreno           NUMERIC(12,2) CHECK (area_terreno >= 0),
    area_construida        NUMERIC(12,2) CHECK (area_construida >= 0),
    pisos                  SMALLINT      CHECK (pisos >= 0),
    elevadores             SMALLINT      CHECK (elevadores >= 0),
    vagas_servidores       SMALLINT      CHECK (vagas_servidores >= 0),
    vagas_visitantes       SMALLINT      CHECK (vagas_visitantes >= 0),
    vagas_pcd              SMALLINT      CHECK (vagas_pcd >= 0),
    acessos_entrada        SMALLINT      CHECK (acessos_entrada >= 0),
    observacao             VARCHAR(2000),
    criado_em              TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por             VARCHAR(100)  NOT NULL,
    alterado_em            TIMESTAMPTZ,
    alterado_por           VARCHAR(100),
    versao                 BIGINT        NOT NULL DEFAULT 0,
    CHECK (data_desocupacao IS NULL OR data_ocupacao IS NULL OR data_desocupacao >= data_ocupacao)
);
CREATE UNIQUE INDEX ux_imovel_nome ON imoveis.imovel (lower(nome));
COMMENT ON COLUMN imoveis.imovel.area_terreno IS 'Metragem total do terreno, em m²';

-- Outras características (cadastradas em Tabelas)
CREATE TABLE imoveis.imovel_caracteristica (
    imovel_id          BIGINT        NOT NULL REFERENCES imoveis.imovel (id) ON DELETE CASCADE,
    caracteristica_id  BIGINT        NOT NULL REFERENCES imoveis.item_apoio (id),
    valor              VARCHAR(200)  NOT NULL,
    PRIMARY KEY (imovel_id, caracteristica_id)
);

-- Contratos do imóvel (locação e demais). Um contrato pode ser rateado entre imóveis.
CREATE TABLE imoveis.contrato_imovel (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    imovel_id           BIGINT        NOT NULL REFERENCES imoveis.imovel (id) ON DELETE CASCADE,
    contrato_id         BIGINT        NOT NULL REFERENCES contratos.contrato (id),
    tipo_contrato_id    BIGINT        NOT NULL REFERENCES imoveis.item_apoio (id),
    percentual_rateio   NUMERIC(5,2)  NOT NULL DEFAULT 100 CHECK (percentual_rateio > 0 AND percentual_rateio <= 100),
    observacao          VARCHAR(1000),
    criado_em           TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por          VARCHAR(100)  NOT NULL,
    alterado_em         TIMESTAMPTZ,
    alterado_por        VARCHAR(100),
    versao              BIGINT        NOT NULL DEFAULT 0,
    UNIQUE (imovel_id, contrato_id)
);
CREATE INDEX ix_contrato_imovel_contrato ON imoveis.contrato_imovel (contrato_id);

-- Obras feitas no imóvel (módulo de Obras); cada obra é de um imóvel só
CREATE TABLE imoveis.obra_imovel (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    imovel_id     BIGINT        NOT NULL REFERENCES imoveis.imovel (id) ON DELETE CASCADE,
    obra_id       BIGINT        NOT NULL UNIQUE REFERENCES obras.obra (id) ON DELETE CASCADE,
    observacao    VARCHAR(1000),
    criado_em     TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por    VARCHAR(100)  NOT NULL,
    alterado_em   TIMESTAMPTZ,
    alterado_por  VARCHAR(100),
    versao        BIGINT        NOT NULL DEFAULT 0
);

CREATE TABLE imoveis.vistoria (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    imovel_id         BIGINT        NOT NULL REFERENCES imoveis.imovel (id) ON DELETE CASCADE,
    data_vistoria     DATE          NOT NULL,
    tipo              VARCHAR(20)   NOT NULL CHECK (tipo IN ('ENTRADA', 'PERIODICA', 'EXTRAORDINARIA', 'SAIDA')),
    responsavel       VARCHAR(200)  NOT NULL,
    resultado         VARCHAR(20)   NOT NULL CHECK (resultado IN ('SEM_PENDENCIAS', 'COM_PENDENCIAS')),
    descricao         VARCHAR(4000),
    pendencias        VARCHAR(4000),
    proxima_vistoria  DATE,
    criado_em         TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por        VARCHAR(100)  NOT NULL,
    alterado_em       TIMESTAMPTZ,
    alterado_por      VARCHAR(100),
    versao            BIGINT        NOT NULL DEFAULT 0,
    CHECK (resultado = 'SEM_PENDENCIAS' OR pendencias IS NOT NULL),
    CHECK (proxima_vistoria IS NULL OR proxima_vistoria > data_vistoria)
);
CREATE INDEX ix_vistoria_imovel ON imoveis.vistoria (imovel_id, data_vistoria);

-- AVCB, CLCB, alvarás, habite-se, laudos
CREATE TABLE imoveis.documento (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    imovel_id           BIGINT        NOT NULL REFERENCES imoveis.imovel (id) ON DELETE CASCADE,
    tipo_documento_id   BIGINT        NOT NULL REFERENCES imoveis.item_apoio (id),
    numero              VARCHAR(50),
    orgao_emissor       VARCHAR(150),
    data_emissao        DATE          NOT NULL,
    data_validade       DATE,         -- vazio: sem validade
    observacao          VARCHAR(2000),
    criado_em           TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por          VARCHAR(100)  NOT NULL,
    alterado_em         TIMESTAMPTZ,
    alterado_por        VARCHAR(100),
    versao              BIGINT        NOT NULL DEFAULT 0,
    CHECK (data_validade IS NULL OR data_validade >= data_emissao)
);
CREATE INDEX ix_documento_imovel ON imoveis.documento (imovel_id);

-- Contas de consumo recorrentes (uma por instalação/ligação/linha) e suas faturas mensais
CREATE TABLE imoveis.servico (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    imovel_id         BIGINT        NOT NULL REFERENCES imoveis.imovel (id) ON DELETE CASCADE,
    tipo_servico_id   BIGINT        NOT NULL REFERENCES imoveis.item_apoio (id),
    fornecedor        VARCHAR(150)  NOT NULL,   -- concessionária, condomínio, operadora
    identificador     VARCHAR(60),              -- nº da instalação, do cliente ou da linha
    contrato_id       BIGINT        REFERENCES contratos.contrato (id),
    dia_vencimento    SMALLINT      CHECK (dia_vencimento BETWEEN 1 AND 31),
    ativo             BOOLEAN       NOT NULL DEFAULT TRUE,
    observacao        VARCHAR(1000),
    criado_em         TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por        VARCHAR(100)  NOT NULL,
    alterado_em       TIMESTAMPTZ,
    alterado_por      VARCHAR(100),
    versao            BIGINT        NOT NULL DEFAULT 0
);
CREATE INDEX ix_servico_imovel ON imoveis.servico (imovel_id);

CREATE TABLE imoveis.fatura (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    servico_id        BIGINT        NOT NULL REFERENCES imoveis.servico (id) ON DELETE CASCADE,
    ano               SMALLINT      NOT NULL CHECK (ano BETWEEN 2000 AND 2100),
    mes               SMALLINT      NOT NULL CHECK (mes BETWEEN 1 AND 12),
    vencimento        DATE,
    valor             NUMERIC(15,2) NOT NULL CHECK (valor >= 0),
    consumo           NUMERIC(15,3) CHECK (consumo >= 0),
    numero_documento  VARCHAR(50),
    data_pagamento    DATE,
    observacao        VARCHAR(1000),
    criado_em         TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por        VARCHAR(100)  NOT NULL,
    alterado_em       TIMESTAMPTZ,
    alterado_por      VARCHAR(100),
    versao            BIGINT        NOT NULL DEFAULT 0,
    UNIQUE (servico_id, ano, mes)
);

-- Gastos de implantação e adaptação da Unidade (mobiliário, rede, divisórias, placas, sinalização, acessibilidade...)
CREATE TABLE imoveis.gasto (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    imovel_id        BIGINT        NOT NULL REFERENCES imoveis.imovel (id) ON DELETE CASCADE,
    categoria_id     BIGINT        NOT NULL REFERENCES imoveis.item_apoio (id),
    data_gasto       DATE          NOT NULL,
    descricao        VARCHAR(500)  NOT NULL,
    valor            NUMERIC(15,2) NOT NULL CHECK (valor > 0),
    fornecedor       VARCHAR(200),
    documento        VARCHAR(60),   -- nota fiscal, empenho
    processo         VARCHAR(30),
    contrato_id      BIGINT        REFERENCES contratos.contrato (id),
    observacao       VARCHAR(1000),
    criado_em        TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por       VARCHAR(100)  NOT NULL,
    alterado_em      TIMESTAMPTZ,
    alterado_por     VARCHAR(100),
    versao           BIGINT        NOT NULL DEFAULT 0
);
CREATE INDEX ix_gasto_imovel ON imoveis.gasto (imovel_id, data_gasto);

-- Perfis padrão: mesmo nível que já têm nos outros módulos
INSERT INTO comum.perfil_acesso (perfil_id, area, nivel)
SELECT p.id, 'IMOVEIS', n.nivel
  FROM comum.perfil p
  JOIN (VALUES ('CONSULTA', 'CONSULTA'), ('GESTOR', 'COMPLETO'), ('OPERADOR', 'EDICAO')) AS n (codigo, nivel)
    ON n.codigo = p.codigo;
