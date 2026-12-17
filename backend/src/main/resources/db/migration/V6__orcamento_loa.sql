-- Módulo de Orçamento: cadastro da LOA completa (pedido de Henrique, 17/12/2026).
-- A LOA tem os dados da lei e a despesa fixada (dotações iniciais). A receita estimada continua
-- sendo a Previsão de Receita do módulo de Receita (valor da LOA), e o resumo junta as duas.

CREATE SCHEMA IF NOT EXISTS orcamento;

-- Tabelas de classificação da despesa: função, subfunção, programa, ação e natureza da despesa
CREATE TABLE orcamento.classificacao_despesa (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    tipo          VARCHAR(20)  NOT NULL CHECK (tipo IN ('FUNCAO', 'SUBFUNCAO', 'PROGRAMA', 'ACAO', 'NATUREZA')),
    codigo        VARCHAR(20)  NOT NULL,
    descricao     VARCHAR(300) NOT NULL,
    ativa         BOOLEAN      NOT NULL DEFAULT TRUE,
    criado_em     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    criado_por    VARCHAR(100) NOT NULL,
    alterado_em   TIMESTAMPTZ,
    alterado_por  VARCHAR(100),
    versao        BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT uk_classificacao_despesa UNIQUE (tipo, codigo)
);

-- LOA de um exercício: em elaboração (aceita mudanças) ou publicada (fica travada)
CREATE TABLE orcamento.loa (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    exercicio        SMALLINT     NOT NULL UNIQUE,
    numero_lei       VARCHAR(30),
    data_lei         DATE,
    data_publicacao  DATE,
    observacao       VARCHAR(500),
    situacao         VARCHAR(20)  NOT NULL DEFAULT 'EM_ELABORACAO' CHECK (situacao IN ('EM_ELABORACAO', 'PUBLICADA')),
    publicada_em     TIMESTAMPTZ,
    publicada_por    VARCHAR(100),
    criado_em        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    criado_por       VARCHAR(100) NOT NULL,
    alterado_em      TIMESTAMPTZ,
    alterado_por     VARCHAR(100),
    versao           BIGINT       NOT NULL DEFAULT 0
);

-- Despesa fixada: dotação inicial por UG + programa de trabalho + natureza da despesa + fonte
CREATE TABLE orcamento.dotacao_inicial (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    loa_id              BIGINT        NOT NULL REFERENCES orcamento.loa (id),
    unidade_gestora_id  BIGINT        NOT NULL REFERENCES comum.unidade_gestora (id),
    funcao_id           BIGINT        NOT NULL REFERENCES orcamento.classificacao_despesa (id),
    subfuncao_id        BIGINT        NOT NULL REFERENCES orcamento.classificacao_despesa (id),
    programa_id         BIGINT        NOT NULL REFERENCES orcamento.classificacao_despesa (id),
    acao_id             BIGINT        NOT NULL REFERENCES orcamento.classificacao_despesa (id),
    natureza_id         BIGINT        NOT NULL REFERENCES orcamento.classificacao_despesa (id),
    fonte_id            BIGINT        NOT NULL REFERENCES receita.fonte_recurso (id),
    valor               NUMERIC(15,2) NOT NULL CHECK (valor > 0),
    criado_em           TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por          VARCHAR(100)  NOT NULL,
    alterado_em         TIMESTAMPTZ,
    alterado_por        VARCHAR(100),
    versao              BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT uk_dotacao_inicial UNIQUE (loa_id, unidade_gestora_id, funcao_id, subfuncao_id, programa_id,
                                          acao_id, natureza_id, fonte_id)
);

CREATE INDEX ix_dotacao_loa_ug ON orcamento.dotacao_inicial (loa_id, unidade_gestora_id);

-- Carga inicial: funções e subfunções (Portaria MOG 42/1999) e naturezas de despesa mais usadas
-- (Portaria Interministerial 163/2001). Programas e ações são do PPA do Estado: cadastrar pela tela.
INSERT INTO orcamento.classificacao_despesa (tipo, codigo, descricao, criado_por) VALUES
    ('FUNCAO', '03', 'ESSENCIAL À JUSTIÇA', 'carga-inicial'),
    ('FUNCAO', '04', 'ADMINISTRAÇÃO', 'carga-inicial'),
    ('FUNCAO', '09', 'PREVIDÊNCIA SOCIAL', 'carga-inicial'),
    ('FUNCAO', '28', 'ENCARGOS ESPECIAIS', 'carga-inicial'),
    ('FUNCAO', '99', 'RESERVA DE CONTINGÊNCIA', 'carga-inicial'),
    ('SUBFUNCAO', '061', 'AÇÃO JUDICIÁRIA', 'carga-inicial'),
    ('SUBFUNCAO', '062', 'DEFESA DO INTERESSE PÚBLICO NO PROCESSO JUDICIÁRIO', 'carga-inicial'),
    ('SUBFUNCAO', '091', 'DEFESA DA ORDEM JURÍDICA', 'carga-inicial'),
    ('SUBFUNCAO', '092', 'REPRESENTAÇÃO JUDICIAL E EXTRAJUDICIAL', 'carga-inicial'),
    ('SUBFUNCAO', '122', 'ADMINISTRAÇÃO GERAL', 'carga-inicial'),
    ('SUBFUNCAO', '126', 'TECNOLOGIA DA INFORMAÇÃO', 'carga-inicial'),
    ('SUBFUNCAO', '128', 'FORMAÇÃO DE RECURSOS HUMANOS', 'carga-inicial'),
    ('SUBFUNCAO', '131', 'COMUNICAÇÃO SOCIAL', 'carga-inicial'),
    ('SUBFUNCAO', '272', 'PREVIDÊNCIA DO REGIME ESTATUTÁRIO', 'carga-inicial'),
    ('SUBFUNCAO', '846', 'OUTROS ENCARGOS ESPECIAIS', 'carga-inicial'),
    ('SUBFUNCAO', '999', 'RESERVA DE CONTINGÊNCIA', 'carga-inicial'),
    ('NATUREZA', '3.1.90.01', 'APOSENTADORIAS, RESERVA REMUNERADA E REFORMAS', 'carga-inicial'),
    ('NATUREZA', '3.1.90.03', 'PENSÕES', 'carga-inicial'),
    ('NATUREZA', '3.1.90.11', 'VENCIMENTOS E VANTAGENS FIXAS - PESSOAL CIVIL', 'carga-inicial'),
    ('NATUREZA', '3.1.90.13', 'OBRIGAÇÕES PATRONAIS', 'carga-inicial'),
    ('NATUREZA', '3.1.90.16', 'OUTRAS DESPESAS VARIÁVEIS - PESSOAL CIVIL', 'carga-inicial'),
    ('NATUREZA', '3.1.90.94', 'INDENIZAÇÕES E RESTITUIÇÕES TRABALHISTAS', 'carga-inicial'),
    ('NATUREZA', '3.1.91.13', 'OBRIGAÇÕES PATRONAIS - INTRAORÇAMENTÁRIAS', 'carga-inicial'),
    ('NATUREZA', '3.3.90.08', 'OUTROS BENEFÍCIOS ASSISTENCIAIS DO SERVIDOR E DO MILITAR', 'carga-inicial'),
    ('NATUREZA', '3.3.90.14', 'DIÁRIAS - CIVIL', 'carga-inicial'),
    ('NATUREZA', '3.3.90.30', 'MATERIAL DE CONSUMO', 'carga-inicial'),
    ('NATUREZA', '3.3.90.33', 'PASSAGENS E DESPESAS COM LOCOMOÇÃO', 'carga-inicial'),
    ('NATUREZA', '3.3.90.36', 'OUTROS SERVIÇOS DE TERCEIROS - PESSOA FÍSICA', 'carga-inicial'),
    ('NATUREZA', '3.3.90.37', 'LOCAÇÃO DE MÃO DE OBRA', 'carga-inicial'),
    ('NATUREZA', '3.3.90.39', 'OUTROS SERVIÇOS DE TERCEIROS - PESSOA JURÍDICA', 'carga-inicial'),
    ('NATUREZA', '3.3.90.40', 'SERVIÇOS DE TECNOLOGIA DA INFORMAÇÃO E COMUNICAÇÃO - PJ', 'carga-inicial'),
    ('NATUREZA', '3.3.90.46', 'AUXÍLIO-ALIMENTAÇÃO', 'carga-inicial'),
    ('NATUREZA', '3.3.90.47', 'OBRIGAÇÕES TRIBUTÁRIAS E CONTRIBUTIVAS', 'carga-inicial'),
    ('NATUREZA', '3.3.90.49', 'AUXÍLIO-TRANSPORTE', 'carga-inicial'),
    ('NATUREZA', '3.3.90.92', 'DESPESAS DE EXERCÍCIOS ANTERIORES', 'carga-inicial'),
    ('NATUREZA', '3.3.90.93', 'INDENIZAÇÕES E RESTITUIÇÕES', 'carga-inicial'),
    ('NATUREZA', '4.4.90.51', 'OBRAS E INSTALAÇÕES', 'carga-inicial'),
    ('NATUREZA', '4.4.90.52', 'EQUIPAMENTOS E MATERIAL PERMANENTE', 'carga-inicial'),
    ('NATUREZA', '9.9.99.99', 'RESERVA DE CONTINGÊNCIA', 'carga-inicial');
