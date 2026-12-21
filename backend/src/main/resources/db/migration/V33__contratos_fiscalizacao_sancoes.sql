-- Contratos: fiscalização, ocorrências, IMR/glosas, atestes e processos sancionatórios
-- (pedido de Henrique, 21/12/2026; Lei 14.133/2021, arts. 117, 155 a 163 e 166).

-- 1) Gestor e fiscais por vigência: tipos de fiscal, titular/substituto, ato de designação e início da designação.
ALTER TABLE contratos.responsavel DROP CONSTRAINT responsavel_papel_check;
ALTER TABLE contratos.responsavel ALTER COLUMN papel TYPE VARCHAR(25);
-- Os fiscais já cadastrados (sem tipo) passam a fiscal técnico; dá para mudar na tela.
UPDATE contratos.responsavel SET papel = 'FISCAL_TECNICO' WHERE papel = 'FISCAL';
ALTER TABLE contratos.responsavel ADD CONSTRAINT ck_responsavel_papel
    CHECK (papel IN ('GESTOR', 'FISCAL_TECNICO', 'FISCAL_ADMINISTRATIVO', 'FISCAL_SETORIAL'));
ALTER TABLE contratos.responsavel ADD COLUMN substituto BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE contratos.responsavel ADD COLUMN ato_designacao VARCHAR(100);
ALTER TABLE contratos.responsavel ADD COLUMN data_inicio DATE;
UPDATE contratos.responsavel SET data_inicio = data_publicacao WHERE data_inicio IS NULL;
COMMENT ON COLUMN contratos.responsavel.ato_designacao IS 'Portaria ou ato que designou o servidor (Lei 14.133, art. 117)';
COMMENT ON COLUMN contratos.responsavel.data_inicio IS 'Início da designação; com data_fim, define em que período o servidor responde pelo contrato';

-- 2) Registro de ocorrências e notificações (art. 117, §1º)
CREATE TABLE contratos.ocorrencia (
    id                         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    contrato_id                BIGINT        NOT NULL REFERENCES contratos.contrato (id),
    numero                     INT           NOT NULL,
    tipo                       VARCHAR(15)   NOT NULL CHECK (tipo IN ('OCORRENCIA', 'NOTIFICACAO')),
    gravidade                  VARCHAR(10)   NOT NULL CHECK (gravidade IN ('LEVE', 'MEDIA', 'GRAVE')),
    data_ocorrencia            DATE          NOT NULL,
    assunto                    VARCHAR(200)  NOT NULL,
    descricao                  VARCHAR(4000) NOT NULL,
    responsavel_id             BIGINT        REFERENCES contratos.responsavel (id),
    -- Sem servidor designado: registrado pelo Administrador ou pela Direção do Departamento de Contratos (login)
    registrado_por_direcao     VARCHAR(100),
    prazo_regularizacao        DATE,
    data_ciencia               DATE,
    resposta                   VARCHAR(4000),
    data_resposta              DATE,
    situacao                   VARCHAR(20)   NOT NULL
        CHECK (situacao IN ('ABERTA', 'REGULARIZADA', 'ENCAMINHADA_SANCAO', 'ARQUIVADA')),
    data_encerramento          DATE,
    processo_sancionatorio_id  BIGINT,
    criado_em                  TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por                 VARCHAR(100)  NOT NULL,
    alterado_em                TIMESTAMPTZ,
    alterado_por               VARCHAR(100),
    versao                     BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT uq_ocorrencia_numero UNIQUE (contrato_id, numero),
    CONSTRAINT ck_ocorrencia_quem CHECK (responsavel_id IS NOT NULL OR registrado_por_direcao IS NOT NULL)
);
CREATE INDEX ix_ocorrencia_contrato ON contratos.ocorrencia (contrato_id, data_ocorrencia);

-- 3) Instrumento de Medição de Resultado (IMR) / Acordo de Nível de Serviço (ANS)
ALTER TABLE contratos.contrato ADD COLUMN glosa_maxima_percentual NUMERIC(7,4)
    CHECK (glosa_maxima_percentual > 0 AND glosa_maxima_percentual <= 100);
COMMENT ON COLUMN contratos.contrato.glosa_maxima_percentual IS 'Limite da soma das glosas do IMR sobre o valor da fatura (vazio = sem limite)';

CREATE TABLE contratos.indicador_imr (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    contrato_id       BIGINT        NOT NULL REFERENCES contratos.contrato (id),
    nome              VARCHAR(200)  NOT NULL,
    finalidade        VARCHAR(1000),
    meta              VARCHAR(500)  NOT NULL,
    forma_afericao    VARCHAR(1000),
    unidade_medida    VARCHAR(30),
    ativo             BOOLEAN       NOT NULL DEFAULT TRUE,
    criado_em         TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por        VARCHAR(100)  NOT NULL,
    alterado_em       TIMESTAMPTZ,
    alterado_por      VARCHAR(100),
    versao            BIGINT        NOT NULL DEFAULT 0
);
CREATE INDEX ix_indicador_imr_contrato ON contratos.indicador_imr (contrato_id);

-- Faixas do indicador: resultado medido -> percentual de glosa sobre a fatura
CREATE TABLE contratos.faixa_indicador (
    indicador_id      BIGINT        NOT NULL REFERENCES contratos.indicador_imr (id) ON DELETE CASCADE,
    ordem             INT           NOT NULL,
    resultado_de      NUMERIC(15,4),
    resultado_ate     NUMERIC(15,4),
    percentual_glosa  NUMERIC(7,4)  NOT NULL CHECK (percentual_glosa >= 0 AND percentual_glosa <= 100),
    PRIMARY KEY (indicador_id, ordem)
);

-- 4) Ateste de faturas, com a avaliação do IMR e as glosas
CREATE TABLE contratos.ateste (
    id                       BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    contrato_id              BIGINT        NOT NULL REFERENCES contratos.contrato (id),
    competencia              DATE          NOT NULL CHECK (EXTRACT(DAY FROM competencia) = 1),
    tipo_documento           VARCHAR(20)   NOT NULL CHECK (tipo_documento IN ('NOTA_FISCAL', 'FATURA', 'OUTROS')),
    numero_documento         VARCHAR(30)   NOT NULL,
    data_emissao             DATE,
    valor_documento          NUMERIC(15,2) NOT NULL CHECK (valor_documento > 0),
    percentual_glosa_imr     NUMERIC(7,4)  NOT NULL DEFAULT 0,
    valor_glosa_imr          NUMERIC(15,2) NOT NULL DEFAULT 0,
    glosa_adicional          NUMERIC(15,2) NOT NULL DEFAULT 0 CHECK (glosa_adicional >= 0),
    motivo_glosa_adicional   VARCHAR(1000),
    valor_atestado           NUMERIC(15,2) NOT NULL CHECK (valor_atestado >= 0),
    responsavel_id           BIGINT        REFERENCES contratos.responsavel (id),
    atestado_por_direcao     VARCHAR(100),
    data_ateste              DATE,
    situacao                 VARCHAR(10)   NOT NULL CHECK (situacao IN ('RASCUNHO', 'ATESTADO')),
    observacao               VARCHAR(2000),
    criado_em                TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por               VARCHAR(100)  NOT NULL,
    alterado_em              TIMESTAMPTZ,
    alterado_por             VARCHAR(100),
    versao                   BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT uq_ateste_documento UNIQUE (contrato_id, tipo_documento, numero_documento)
);
CREATE INDEX ix_ateste_contrato ON contratos.ateste (contrato_id, competencia);

CREATE TABLE contratos.resultado_ateste (
    ateste_id         BIGINT        NOT NULL REFERENCES contratos.ateste (id) ON DELETE CASCADE,
    indicador_id      BIGINT        NOT NULL REFERENCES contratos.indicador_imr (id),
    resultado         NUMERIC(15,4) NOT NULL,
    percentual_glosa  NUMERIC(7,4)  NOT NULL,
    justificativa     VARCHAR(1000),
    PRIMARY KEY (ateste_id, indicador_id)
);

-- Previsão contratual de desconto da multa no faturamento
ALTER TABLE contratos.contrato ADD COLUMN desconto_multa_faturamento BOOLEAN NOT NULL DEFAULT FALSE;
COMMENT ON COLUMN contratos.contrato.desconto_multa_faturamento IS 'O contrato prevê desconto de multa no faturamento';

-- 5) Processos sancionatórios (arts. 155 a 163 e 166)
CREATE TABLE contratos.processo_sancionatorio (
    id                       BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    contrato_id              BIGINT        NOT NULL REFERENCES contratos.contrato (id),
    fornecedor_id            BIGINT        NOT NULL REFERENCES contratos.fornecedor (id),
    processo_administrativo  VARCHAR(30),
    data_abertura            DATE          NOT NULL,
    infracao                 VARCHAR(5)    NOT NULL,
    sancao_proposta          VARCHAR(15)   NOT NULL
        CHECK (sancao_proposta IN ('ADVERTENCIA', 'MULTA', 'IMPEDIMENTO', 'INIDONEIDADE')),
    descricao_fatos          VARCHAR(4000) NOT NULL,
    data_notificacao         DATE,
    data_defesa              DATE,
    decisao                  VARCHAR(10)   CHECK (decisao IN ('APLICADA', 'ARQUIVADA')),
    data_decisao             DATE,
    fundamento_decisao       VARCHAR(4000),
    sancao_aplicada          VARCHAR(15)
        CHECK (sancao_aplicada IN ('ADVERTENCIA', 'MULTA', 'IMPEDIMENTO', 'INIDONEIDADE')),
    valor_multa              NUMERIC(15,2) CHECK (valor_multa > 0),
    prazo_meses              SMALLINT      CHECK (prazo_meses > 0),
    data_inicio_efeitos      DATE,
    data_fim_efeitos         DATE,
    data_publicacao          DATE,
    data_intimacao_decisao   DATE,
    data_recurso             DATE,
    resultado_recurso        VARCHAR(25)
        CHECK (resultado_recurso IN ('PROVIDO', 'PARCIALMENTE_PROVIDO', 'NAO_PROVIDO')),
    data_julgamento_recurso  DATE,
    forma_cobranca_multa     VARCHAR(25)
        CHECK (forma_cobranca_multa IN ('DESCONTO_PAGAMENTO', 'GARANTIA', 'GUIA_RECOLHIMENTO', 'COBRANCA_JUDICIAL')),
    situacao_multa           VARCHAR(25)
        CHECK (situacao_multa IN ('A_RECOLHER', 'DESCONTADA', 'PAGA', 'DIVIDA_ATIVA')),
    data_registro_cadastro   DATE,
    observacao               VARCHAR(2000),
    criado_em                TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por               VARCHAR(100)  NOT NULL,
    alterado_em              TIMESTAMPTZ,
    alterado_por             VARCHAR(100),
    versao                   BIGINT        NOT NULL DEFAULT 0
);
CREATE INDEX ix_processo_sancionatorio_contrato ON contratos.processo_sancionatorio (contrato_id);
COMMENT ON COLUMN contratos.processo_sancionatorio.infracao IS 'Inciso do art. 155 da Lei 14.133/2021 (I a XII)';
COMMENT ON COLUMN contratos.processo_sancionatorio.data_registro_cadastro IS 'Registro no CEIS/CNEP (art. 161: até 15 dias úteis da aplicação)';

ALTER TABLE contratos.ocorrencia ADD CONSTRAINT fk_ocorrencia_processo
    FOREIGN KEY (processo_sancionatorio_id) REFERENCES contratos.processo_sancionatorio (id);

-- Lançamento do desconto da multa no ateste da fatura
CREATE TABLE contratos.desconto_multa (
    ateste_id                  BIGINT        NOT NULL REFERENCES contratos.ateste (id) ON DELETE CASCADE,
    processo_sancionatorio_id  BIGINT        NOT NULL REFERENCES contratos.processo_sancionatorio (id),
    valor                      NUMERIC(15,2) NOT NULL CHECK (valor > 0),
    PRIMARY KEY (ateste_id, processo_sancionatorio_id)
);
ALTER TABLE contratos.ateste ADD COLUMN valor_multas_descontadas NUMERIC(15,2) NOT NULL DEFAULT 0;
ALTER TABLE contratos.ateste ADD COLUMN valor_a_pagar NUMERIC(15,2) NOT NULL DEFAULT 0 CHECK (valor_a_pagar >= 0);

-- Perfil padrão pedido por Henrique: Diretor do Departamento de Contratos
INSERT INTO comum.perfil (nome, descricao, codigo, acesso_total) VALUES
    ('Diretor do Departamento de Contratos',
     'Acesso completo a Contratos e às Atas; registra ocorrências e atesta faturas de qualquer contrato, sem estar designado.',
     'DIRETOR_CONTRATOS', FALSE);
INSERT INTO comum.perfil_acesso (perfil_id, area, nivel)
SELECT p.id, a.area, 'COMPLETO'
  FROM comum.perfil p, (VALUES ('CONTRATOS'), ('CONTRATOS_DIRECAO'), ('ATAS')) AS a (area)
 WHERE p.codigo = 'DIRETOR_CONTRATOS';
