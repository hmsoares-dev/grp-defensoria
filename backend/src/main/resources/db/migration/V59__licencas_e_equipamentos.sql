-- Licenças de software, celulares e modems distribuídos, com os termos de recebimento e de devolução.
CREATE SCHEMA IF NOT EXISTS equipamentos;

-- O texto do termo é uma regra com vigência, como as outras, e não cabe em 250 letras
ALTER TABLE comum.regra_vigencia ALTER COLUMN valor TYPE VARCHAR(8000);

CREATE TABLE equipamentos.aparelho (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    especie          VARCHAR(20)   NOT NULL CHECK (especie IN ('CELULAR', 'MODEM')),
    modelo           VARCHAR(150)  NOT NULL,
    imei             VARCHAR(15)   NOT NULL UNIQUE,
    imei2            VARCHAR(15)   UNIQUE,
    linha            VARCHAR(14),
    operadora        VARCHAR(30),
    patrimonio       VARCHAR(50),
    contrato         VARCHAR(100),
    observacao       VARCHAR(1000),
    situacao         VARCHAR(20)   NOT NULL
        CHECK (situacao IN ('DISPONIVEL', 'EM_USO', 'MANUTENCAO', 'EXTRAVIADO', 'BAIXADO')),
    motivo_situacao  VARCHAR(1000),
    criado_em        TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por       VARCHAR(100)  NOT NULL,
    alterado_em      TIMESTAMPTZ,
    alterado_por     VARCHAR(100),
    versao           BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT ck_aparelho_imei CHECK (imei2 <> imei)
);
-- A linha está em um aparelho por vez; a do extraviado ou baixado pode passar para outro
CREATE UNIQUE INDEX ux_aparelho_linha ON equipamentos.aparelho (linha) WHERE situacao NOT IN ('EXTRAVIADO', 'BAIXADO');
COMMENT ON COLUMN equipamentos.aparelho.operadora IS 'Lista EQUIPAMENTO_OPERADORA (comum.item_lista)';

CREATE TABLE equipamentos.entrega_aparelho (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    aparelho_id      BIGINT        NOT NULL REFERENCES equipamentos.aparelho (id),
    responsavel      VARCHAR(150)  NOT NULL,
    matricula        VARCHAR(30),
    cargo            VARCHAR(150),
    unidade_id       BIGINT        REFERENCES unidades.unidade (id),
    data_entrega     DATE          NOT NULL,
    sei              VARCHAR(50),
    observacao       VARCHAR(1000),
    linha            VARCHAR(14),
    acessorios       VARCHAR(500),
    estado           VARCHAR(200),
    termo_recebimento TEXT         NOT NULL,
    desfecho         VARCHAR(20)   CHECK (desfecho IN ('DEVOLVIDO', 'EXTRAVIADO')),
    data_devolucao   DATE,
    recebedor        VARCHAR(150),
    acessorios_devolvidos VARCHAR(500),
    estado_devolucao VARCHAR(200),
    sei_devolucao    VARCHAR(50),
    observacao_devolucao VARCHAR(1000),
    termo_devolucao  TEXT,
    criado_em        TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por       VARCHAR(100)  NOT NULL,
    alterado_em      TIMESTAMPTZ,
    alterado_por     VARCHAR(100),
    versao           BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT ck_entrega_desfecho CHECK ((desfecho IS NULL) = (data_devolucao IS NULL)),
    CONSTRAINT ck_entrega_periodo CHECK (data_devolucao >= data_entrega)
);
CREATE INDEX ix_entrega_aparelho ON equipamentos.entrega_aparelho (aparelho_id);
CREATE INDEX ix_entrega_aparelho_unidade ON equipamentos.entrega_aparelho (unidade_id);
CREATE UNIQUE INDEX ux_entrega_aberta ON equipamentos.entrega_aparelho (aparelho_id) WHERE desfecho IS NULL;
COMMENT ON COLUMN equipamentos.entrega_aparelho.sei IS 'Número do SEI que tem o termo de recebimento';
COMMENT ON COLUMN equipamentos.entrega_aparelho.linha IS 'Linha que estava no aparelho enquanto ficou com a pessoa';
COMMENT ON COLUMN equipamentos.entrega_aparelho.termo_recebimento IS 'Texto pronto; não muda depois de informado o número do SEI';

CREATE TABLE equipamentos.licenca (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    produto          VARCHAR(200)  NOT NULL,
    fabricante       VARCHAR(150),
    tipo             VARCHAR(30)   NOT NULL,
    quantidade       INTEGER       NOT NULL CHECK (quantidade > 0),
    inicio           DATE,
    fim              DATE,
    contrato         VARCHAR(100),
    sei              VARCHAR(50),
    observacao       VARCHAR(1000),
    criado_em        TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por       VARCHAR(100)  NOT NULL,
    alterado_em      TIMESTAMPTZ,
    alterado_por     VARCHAR(100),
    versao           BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT ck_licenca_validade CHECK (fim >= inicio)
);
COMMENT ON COLUMN equipamentos.licenca.tipo IS 'Lista LICENCA_TIPO (comum.item_lista)';

CREATE TABLE equipamentos.distribuicao_licenca (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    licenca_id       BIGINT        NOT NULL REFERENCES equipamentos.licenca (id),
    responsavel      VARCHAR(150),
    matricula        VARCHAR(30),
    cargo            VARCHAR(150),
    unidade_id       BIGINT        REFERENCES unidades.unidade (id),
    data_entrega     DATE          NOT NULL,
    sei              VARCHAR(50),
    observacao       VARCHAR(1000),
    quantidade       INTEGER       NOT NULL CHECK (quantidade > 0),
    conta            VARCHAR(200),
    data_retirada    DATE,
    motivo_retirada  VARCHAR(500),
    criado_em        TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por       VARCHAR(100)  NOT NULL,
    alterado_em      TIMESTAMPTZ,
    alterado_por     VARCHAR(100),
    versao           BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT ck_distribuicao_quem CHECK (responsavel IS NOT NULL OR unidade_id IS NOT NULL),
    CONSTRAINT ck_distribuicao_periodo CHECK (data_retirada >= data_entrega)
);
CREATE INDEX ix_distribuicao_licenca ON equipamentos.distribuicao_licenca (licenca_id);
CREATE INDEX ix_distribuicao_unidade ON equipamentos.distribuicao_licenca (unidade_id);

INSERT INTO comum.regra_vigencia (regra, valor, inicio, motivo, criado_por) VALUES
    ('EQUIPAMENTO_AVISO_SEI', '5', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('EQUIPAMENTO_CONFERE_IMEI', 'EXIGE', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('LICENCA_AVISO_VENCIMENTO', '60', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('LICENCA_ACIMA_DO_SALDO', 'BLOQUEIA', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('EQUIPAMENTO_TERMO_RECEBIMENTO', 'TERMO DE RECEBIMENTO DE EQUIPAMENTO

Eu, {responsavel}, matrícula {matricula}, cargo {cargo}, Unidade {unidade}, declaro que recebi da Defensoria Pública do Estado de São Paulo, em {data_entrega}, o equipamento descrito abaixo, para uso em serviço.

Equipamento: {equipamento}
Modelo: {modelo}
IMEI: {imei}
Número da linha: {linha}
Operadora: {operadora}
Patrimônio: {patrimonio}
Acessórios: {acessorios}
Estado do equipamento: {estado}
Observação: {observacao}

Comprometo-me a:
1. usar o equipamento e a linha no interesse do serviço;
2. cuidar da conservação do equipamento e dos acessórios e não os ceder a outra pessoa;
3. comunicar imediatamente defeito, perda, furto ou roubo, com o boletim de ocorrência quando for o caso;
4. devolver o equipamento e os acessórios quando solicitado e também em caso de afastamento, mudança de Unidade ou desligamento.

{responsavel}
{cargo}', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('EQUIPAMENTO_TERMO_DEVOLUCAO', 'TERMO DE DEVOLUÇÃO DE EQUIPAMENTO

Declaro que recebi de {responsavel}, matrícula {matricula}, cargo {cargo}, Unidade {unidade}, em {data_devolucao}, a devolução do equipamento descrito abaixo, que estava com essa pessoa desde {data_entrega}.

Equipamento: {equipamento}
Modelo: {modelo}
IMEI: {imei}
Número da linha: {linha}
Operadora: {operadora}
Patrimônio: {patrimonio}
Acessórios entregues: {acessorios}
Acessórios devolvidos: {acessorios_devolvidos}
Estado na devolução: {estado_devolucao}
Observação: {observacao_devolucao}

Recebido por: {recebedor}
Devolvido por: {responsavel}', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao');

INSERT INTO comum.item_lista (lista, codigo, descricao, inicio, motivo, criado_por) VALUES
    ('EQUIPAMENTO_OPERADORA', 'CLARO', 'Claro', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('EQUIPAMENTO_OPERADORA', 'TIM', 'TIM', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('EQUIPAMENTO_OPERADORA', 'VIVO', 'Vivo', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('EQUIPAMENTO_OPERADORA', 'OUTRA', 'Outra', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('EQUIPAMENTO_ACESSORIO', 'CARREGADOR', 'Carregador', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('EQUIPAMENTO_ACESSORIO', 'CABO_USB', 'Cabo USB', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('EQUIPAMENTO_ACESSORIO', 'CHIP', 'Chip', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('EQUIPAMENTO_ACESSORIO', 'CAPA', 'Capa', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('EQUIPAMENTO_ACESSORIO', 'PELICULA', 'Película', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('EQUIPAMENTO_ACESSORIO', 'FONE_DE_OUVIDO', 'Fone de ouvido', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('EQUIPAMENTO_ACESSORIO', 'CAIXA', 'Caixa e manual', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('EQUIPAMENTO_ESTADO', 'NOVO', 'Novo', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('EQUIPAMENTO_ESTADO', 'BOM', 'Usado, em bom estado', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('EQUIPAMENTO_ESTADO', 'MARCAS', 'Usado, com marcas de uso', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('EQUIPAMENTO_ESTADO', 'DEFEITO', 'Com defeito', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('EQUIPAMENTO_ESTADO', 'QUEBRADO', 'Quebrado', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('LICENCA_TIPO', 'ASSINATURA', 'Assinatura (com prazo)', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('LICENCA_TIPO', 'PERMANENTE', 'Permanente (sem prazo)', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('LICENCA_TIPO', 'OUTRO', 'Outro', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao');

INSERT INTO comum.perfil_acesso (perfil_id, area, nivel)
SELECT p.id, 'EQUIPAMENTOS', n.nivel
  FROM comum.perfil p
  JOIN (VALUES ('MASTER', 'COMPLETO'), ('GESTOR', 'COMPLETO'), ('CONSULTA', 'CONSULTA'), ('AUDITORIA', 'CONSULTA')) AS n (codigo, nivel)
    ON n.codigo = p.codigo;
