-- Módulo de Gestão de Frota (pedido de Henrique, 20/12/2026).
-- Quatro modos de transporte: veículo próprio, veículo locado, aplicativo de transporte e cartão combustível.
-- As Unidades (fiscais) preenchem os atestados de utilização no GRP: locação e aplicativo por mês,
-- combustível por quinzena (1ª: dias 1 a 15, prazo dia 20; 2ª: dia 16 ao fim do mês, prazo dia 5 do mês seguinte).
-- Veículo próprio não tem atestado: tem acompanhamento de revisões e reparos.

CREATE SCHEMA IF NOT EXISTS frota;

-- Unidades da Defensoria e os serviços de transporte de que cada uma dispõe
CREATE TABLE frota.unidade (
    id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    nome                 VARCHAR(150) NOT NULL UNIQUE,
    sigla                VARCHAR(20),
    regional             VARCHAR(100),
    endereco             VARCHAR(300),
    ativa                BOOLEAN      NOT NULL DEFAULT TRUE,
    usa_veiculo_proprio  BOOLEAN      NOT NULL DEFAULT FALSE,
    usa_locacao          BOOLEAN      NOT NULL DEFAULT FALSE,
    usa_aplicativo       BOOLEAN      NOT NULL DEFAULT FALSE,
    usa_combustivel      BOOLEAN      NOT NULL DEFAULT FALSE,
    criado_em            TIMESTAMPTZ  NOT NULL DEFAULT now(),
    criado_por           VARCHAR(100) NOT NULL,
    alterado_em          TIMESTAMPTZ,
    alterado_por         VARCHAR(100),
    versao               BIGINT       NOT NULL DEFAULT 0
);

-- Empresas contratadas para cada serviço (locadora, aplicativo, cartão combustível, oficina)
CREATE TABLE frota.empresa (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    servico          VARCHAR(20)  NOT NULL CHECK (servico IN ('LOCACAO', 'APLICATIVO', 'COMBUSTIVEL', 'MANUTENCAO')),
    nome             VARCHAR(200) NOT NULL,
    cnpj             VARCHAR(14),
    numero_contrato  VARCHAR(30),
    vigencia_fim     DATE,
    ativa            BOOLEAN      NOT NULL DEFAULT TRUE,
    criado_em        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    criado_por       VARCHAR(100) NOT NULL,
    alterado_em      TIMESTAMPTZ,
    alterado_por     VARCHAR(100),
    versao           BIGINT       NOT NULL DEFAULT 0,
    UNIQUE (servico, nome)
);

CREATE TABLE frota.veiculo (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    propriedade         VARCHAR(10)   NOT NULL CHECK (propriedade IN ('PROPRIO', 'LOCADO')),
    placa               VARCHAR(7)    NOT NULL UNIQUE,
    prefixo             VARCHAR(20),
    marca_modelo        VARCHAR(100)  NOT NULL,
    ano_fabricacao      SMALLINT,
    ano_modelo          SMALLINT,
    cor                 VARCHAR(30),
    combustivel         VARCHAR(15)   NOT NULL CHECK (combustivel IN ('FLEX', 'GASOLINA', 'ETANOL', 'DIESEL', 'ELETRICO', 'HIBRIDO')),
    renavam             VARCHAR(11),
    unidade_id          BIGINT        NOT NULL REFERENCES frota.unidade (id),
    locadora_id         BIGINT        REFERENCES frota.empresa (id),
    valor_mensal        NUMERIC(17,2) CHECK (valor_mensal >= 0),
    com_motorista       BOOLEAN       NOT NULL DEFAULT FALSE,
    cartao_combustivel  VARCHAR(40),
    km_atual            INTEGER       CHECK (km_atual >= 0),
    ativo               BOOLEAN       NOT NULL DEFAULT TRUE,
    observacao          VARCHAR(1000),
    criado_em           TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por          VARCHAR(100)  NOT NULL,
    alterado_em         TIMESTAMPTZ,
    alterado_por        VARCHAR(100),
    versao              BIGINT        NOT NULL DEFAULT 0,
    CHECK (propriedade = 'LOCADO' OR (locadora_id IS NULL AND valor_mensal IS NULL))
);

-- Atestado de utilização do serviço, preenchido pela Unidade (fiscal)
CREATE TABLE frota.atestado (
    id                 BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    tipo               VARCHAR(15)   NOT NULL CHECK (tipo IN ('LOCACAO', 'APLICATIVO', 'COMBUSTIVEL')),
    unidade_id         BIGINT        NOT NULL REFERENCES frota.unidade (id),
    empresa_id         BIGINT        REFERENCES frota.empresa (id),
    ano                SMALLINT      NOT NULL,
    mes                SMALLINT      NOT NULL CHECK (mes BETWEEN 1 AND 12),
    quinzena           SMALLINT      NOT NULL CHECK (quinzena IN (0, 1, 2)),  -- 0 = mês inteiro
    periodo_inicio     DATE          NOT NULL,
    periodo_fim        DATE          NOT NULL,
    prazo              DATE          NOT NULL,
    houve_utilizacao   BOOLEAN       NOT NULL,
    avaliacao          VARCHAR(25)   CHECK (avaliacao IN ('SATISFATORIO', 'PARCIALMENTE_SATISFATORIO', 'INSATISFATORIO')),
    ocorrencias        VARCHAR(4000),
    responsavel_nome   VARCHAR(150),
    responsavel_cargo  VARCHAR(150),
    situacao           VARCHAR(15)   NOT NULL CHECK (situacao IN ('RASCUNHO', 'ENVIADO')),
    enviado_em         TIMESTAMPTZ,
    enviado_por        VARCHAR(100),
    devolucao_motivo   VARCHAR(1000),
    criado_em          TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por         VARCHAR(100)  NOT NULL,
    alterado_em        TIMESTAMPTZ,
    alterado_por       VARCHAR(100),
    versao             BIGINT        NOT NULL DEFAULT 0,
    CHECK ((tipo = 'COMBUSTIVEL') = (quinzena <> 0)),
    UNIQUE (tipo, unidade_id, ano, mes, quinzena)
);
CREATE INDEX ix_atestado_competencia ON frota.atestado (ano, mes);

-- Locação: veículos locados da Unidade no mês, com a quilometragem
CREATE TABLE frota.atestado_veiculo (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    atestado_id  BIGINT        NOT NULL REFERENCES frota.atestado (id) ON DELETE CASCADE,
    veiculo_id   BIGINT        NOT NULL REFERENCES frota.veiculo (id),
    km_inicial   INTEGER       CHECK (km_inicial >= 0),
    km_final     INTEGER       CHECK (km_final >= 0),
    valor_mensal NUMERIC(17,2),  -- valor da locação no mês em que foi atestado (para o acompanhamento de gastos)
    observacao   VARCHAR(1000),
    UNIQUE (atestado_id, veiculo_id)
);

-- Aplicativo de transporte: corridas do mês
CREATE TABLE frota.atestado_corrida (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    atestado_id     BIGINT        NOT NULL REFERENCES frota.atestado (id) ON DELETE CASCADE,
    data            DATE          NOT NULL,
    numero_chamado  VARCHAR(30),
    solicitante     VARCHAR(150)  NOT NULL,
    passageiro      VARCHAR(150),
    origem          VARCHAR(300),
    destino         VARCHAR(300)  NOT NULL,
    justificativa   VARCHAR(500)  NOT NULL,
    km              NUMERIC(9,1)  CHECK (km >= 0),
    valor           NUMERIC(17,2) CHECK (valor >= 0)
);

-- Cartão combustível: abastecimentos da quinzena
CREATE TABLE frota.atestado_abastecimento (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    atestado_id  BIGINT        NOT NULL REFERENCES frota.atestado (id) ON DELETE CASCADE,
    data         DATE          NOT NULL,
    cupom        VARCHAR(30),
    veiculo_id   BIGINT        NOT NULL REFERENCES frota.veiculo (id),
    posto        VARCHAR(150),
    hodometro    INTEGER       CHECK (hodometro >= 0),
    combustivel  VARCHAR(15)   NOT NULL CHECK (combustivel IN ('GASOLINA', 'ETANOL', 'DIESEL')),
    litros       NUMERIC(10,3) NOT NULL CHECK (litros > 0),
    valor        NUMERIC(17,2) NOT NULL CHECK (valor > 0)
);

-- Veículo próprio: revisões e reparos
CREATE TABLE frota.manutencao (
    id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    veiculo_id             BIGINT        NOT NULL REFERENCES frota.veiculo (id),
    tipo                   VARCHAR(10)   NOT NULL CHECK (tipo IN ('REVISAO', 'REPARO')),
    situacao               VARCHAR(15)   NOT NULL CHECK (situacao IN ('AGENDADA', 'EM_ANDAMENTO', 'CONCLUIDA')),
    data_entrada           DATE          NOT NULL,
    data_saida             DATE,
    km                     INTEGER       CHECK (km >= 0),
    oficina                VARCHAR(200),
    descricao              VARCHAR(2000) NOT NULL,
    documento              VARCHAR(50),
    valor                  NUMERIC(17,2) CHECK (valor >= 0),
    proxima_revisao_data   DATE,
    proxima_revisao_km     INTEGER       CHECK (proxima_revisao_km >= 0),
    criado_em              TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por             VARCHAR(100)  NOT NULL,
    alterado_em            TIMESTAMPTZ,
    alterado_por           VARCHAR(100),
    versao                 BIGINT        NOT NULL DEFAULT 0,
    CHECK (data_saida IS NULL OR data_saida >= data_entrada)
);
CREATE INDEX ix_manutencao_veiculo ON frota.manutencao (veiculo_id);
