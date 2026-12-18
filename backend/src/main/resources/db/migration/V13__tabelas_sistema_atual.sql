-- Módulo Tabelas (pedido de Henrique, 18/12/2026): replicar as tabelas do menu "Cadastros" do sistema
-- atual (online.defensoria.sp.def.br/despesa). As tabelas que o GRP já tinha (naturezas, fontes,
-- classificações do orçamento e listas de apoio de contratos) só mudam de lugar no menu; aqui ficam as novas.
-- Consultar e alterar: só o Administrador.
CREATE SCHEMA IF NOT EXISTS tabelas;

-- Tabelas simples (código opcional + descrição), uma linha por item, separadas por tipo.
CREATE TABLE tabelas.item_tabela (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    tipo          VARCHAR(40)  NOT NULL CHECK (tipo IN ('MODULO', 'STATUS', 'TIPO_CONTA', 'TIPO_CENTRO_CUSTO',
                                                       'TIPO_CERTIDAO_FORNECEDOR', 'TIPO_ASSUNTO_CONTATO',
                                                       'CATEGORIA_PARCERIA', 'SETOR_PARCERIA', 'EVENTO_PAGAMENTO',
                                                       'TIPO_DOCUMENTO_PAGAMENTO')),
    codigo        VARCHAR(30),
    descricao     VARCHAR(300) NOT NULL,
    modulo_id     BIGINT       REFERENCES tabelas.item_tabela (id),
    ativo         BOOLEAN      NOT NULL DEFAULT TRUE,
    criado_em     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    criado_por    VARCHAR(100) NOT NULL,
    alterado_em   TIMESTAMPTZ,
    alterado_por  VARCHAR(100),
    versao        BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT uk_item_tabela UNIQUE (tipo, modulo_id, descricao) -- itens sem módulo: conferido na aplicação
);
COMMENT ON TABLE tabelas.item_tabela IS 'Tabelas simples do módulo Tabelas (tipo de conta, setor de parceria, evento de pagamento...)';
COMMENT ON COLUMN tabelas.item_tabela.modulo_id IS 'Só para STATUS: o módulo (item do tipo MODULO) a que o status pertence';

-- Plano de contas (tela "Conta" do sistema atual)
CREATE TABLE tabelas.conta (
    id                    BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    codigo                VARCHAR(30)   NOT NULL UNIQUE,
    descricao             VARCHAR(300)  NOT NULL,
    natureza_despesa_id   BIGINT        REFERENCES orcamento.classificacao_despesa (id),
    tipo_conta_id         BIGINT        NOT NULL REFERENCES tabelas.item_tabela (id),
    conta_substituida_id  BIGINT        REFERENCES tabelas.conta (id),
    inicio                DATE          NOT NULL,
    ativa                 BOOLEAN       NOT NULL DEFAULT TRUE,
    observacao            VARCHAR(1000),
    criado_em             TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por            VARCHAR(100)  NOT NULL,
    alterado_em           TIMESTAMPTZ,
    alterado_por          VARCHAR(100),
    versao                BIGINT        NOT NULL DEFAULT 0
);

-- Período de vigência: faixas de dias para o alerta de vencimento, com os e-mails avisados, por módulo
CREATE TABLE tabelas.periodo_vigencia (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    modulo_id     BIGINT        NOT NULL REFERENCES tabelas.item_tabela (id),
    dias_de       INTEGER       NOT NULL CHECK (dias_de >= 0),
    dias_ate      INTEGER       NOT NULL CHECK (dias_ate >= dias_de),
    emails        VARCHAR(2000) NOT NULL,
    ativo         BOOLEAN       NOT NULL DEFAULT TRUE,
    criado_em     TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por    VARCHAR(100)  NOT NULL,
    alterado_em   TIMESTAMPTZ,
    alterado_por  VARCHAR(100),
    versao        BIGINT        NOT NULL DEFAULT 0
);

-- Autorização de Reserva para assinatura: configuração (quem assina, por UG e validade) e substituições
CREATE TABLE tabelas.assinante_ar (
    id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    unidade_gestora_id   BIGINT        NOT NULL REFERENCES comum.unidade_gestora (id),
    nome                 VARCHAR(200)  NOT NULL,
    cargo                VARCHAR(200)  NOT NULL,
    inicio               DATE          NOT NULL,
    fim                  DATE          CHECK (fim IS NULL OR fim >= inicio),
    criado_em            TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por           VARCHAR(100)  NOT NULL,
    alterado_em          TIMESTAMPTZ,
    alterado_por         VARCHAR(100),
    versao               BIGINT        NOT NULL DEFAULT 0
);

CREATE TABLE tabelas.substituicao_ar (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    assinante_id   BIGINT        NOT NULL REFERENCES tabelas.assinante_ar (id),
    nome           VARCHAR(200)  NOT NULL,
    cargo          VARCHAR(200)  NOT NULL,
    inicio         DATE          NOT NULL,
    fim            DATE          NOT NULL CHECK (fim >= inicio),
    motivo         VARCHAR(500),
    criado_em      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por     VARCHAR(100)  NOT NULL,
    alterado_em    TIMESTAMPTZ,
    alterado_por   VARCHAR(100),
    versao         BIGINT        NOT NULL DEFAULT 0
);

-- Filtro de receita: agrupamento nomeado de pares fonte de recurso + natureza de receita
CREATE TABLE receita.filtro_receita (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    nome          VARCHAR(100) NOT NULL UNIQUE,
    ativo         BOOLEAN      NOT NULL DEFAULT TRUE,
    criado_em     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    criado_por    VARCHAR(100) NOT NULL,
    alterado_em   TIMESTAMPTZ,
    alterado_por  VARCHAR(100),
    versao        BIGINT       NOT NULL DEFAULT 0
);

CREATE TABLE receita.filtro_receita_item (
    filtro_id     BIGINT NOT NULL REFERENCES receita.filtro_receita (id) ON DELETE CASCADE,
    fonte_id      BIGINT NOT NULL REFERENCES receita.fonte_recurso (id),
    natureza_id   BIGINT NOT NULL REFERENCES receita.natureza_receita (id),
    PRIMARY KEY (filtro_id, fonte_id, natureza_id)
);

-- ---------- Carga inicial com o que se sabe do sistema atual ----------
INSERT INTO tabelas.item_tabela (tipo, descricao, criado_por) VALUES
    ('MODULO', 'Certidão', 'carga-inicial'),
    ('MODULO', 'Contrato', 'carga-inicial'),
    ('MODULO', 'Despesas sem contrato', 'carga-inicial'),
    ('MODULO', 'Parceria', 'carga-inicial'),
    ('MODULO', 'Registro de Preço', 'carga-inicial'),
    ('TIPO_CONTA', 'Despesa', 'carga-inicial'),
    ('TIPO_CONTA', 'Receita', 'carga-inicial'),
    ('TIPO_DOCUMENTO_PAGAMENTO', 'Nota fiscal', 'carga-inicial'),
    ('TIPO_DOCUMENTO_PAGAMENTO', 'Fatura', 'carga-inicial'),
    ('TIPO_DOCUMENTO_PAGAMENTO', 'Outros', 'carga-inicial');

INSERT INTO tabelas.item_tabela (tipo, descricao, modulo_id, criado_por)
SELECT 'STATUS', s.descricao, m.id, 'carga-inicial'
FROM tabelas.item_tabela m
CROSS JOIN (VALUES ('Aguardando ordem de serviço'), ('Em execução'), ('Encerrado'),
                   ('Encerrado com sancionatório'), ('Rescindido')) AS s (descricao)
WHERE m.tipo = 'MODULO' AND m.descricao = 'Contrato';

-- Filtros de receita do sistema atual (Tesouro, Arrecadação FAJ, EDEPE), com os pares que existirem na carga
INSERT INTO receita.filtro_receita (nome, criado_por) VALUES
    ('Tesouro', 'carga-inicial'), ('Arrecadação FAJ', 'carga-inicial'), ('EDEPE', 'carga-inicial');

INSERT INTO receita.filtro_receita_item (filtro_id, fonte_id, natureza_id)
SELECT f.id, fr.id, nr.id
FROM (VALUES ('Tesouro', '001.001.001', '9999.99.99'),
             ('Arrecadação FAJ', '002.001.055', '1122.01.11'),
             ('Arrecadação FAJ', '002.002.541', '1915.99.01'),
             ('Arrecadação FAJ', '002.002.541', '1915.99.02'),
             ('Arrecadação FAJ', '002.002.541', '1932.99.01'),
             ('Arrecadação FAJ', '002.002.541', '1932.99.06'),
             ('Arrecadação FAJ', '002.002.541', '1932.99.20'),
             ('Arrecadação FAJ', '002.002.541', '1932.99.22')) AS p (filtro, fonte, natureza)
JOIN receita.filtro_receita f ON f.nome = p.filtro
JOIN receita.fonte_recurso fr ON fr.codigo = p.fonte
JOIN receita.natureza_receita nr ON nr.codigo = p.natureza;

-- EDEPE (fonte 003.001.114 - FUNDEPE): a lista de naturezas ligadas a ela no sistema atual ainda não foi
-- copiada; o filtro nasce vazio e o Administrador inclui os pares pela tela.

-- Atalhos da tela inicial que apontavam para as telas que mudaram para o módulo Tabelas
UPDATE comum.preferencia_tela_inicial
SET atalhos = regexp_replace(regexp_replace(regexp_replace(regexp_replace(atalhos,
              '(^|,)receita\.naturezas(?=,|$)', '\1tabelas.naturezas-receita', 'g'),
              '(^|,)receita\.fontes(?=,|$)', '\1tabelas.fontes-recurso', 'g'),
              '(^|,)orcamento\.(funcoes|subfuncoes|programas|acoes|naturezas-despesa)(?=,|$)', '\1tabelas.\2', 'g'),
              '(^|,)contratos\.apoio-([a-z-]+)(?=,|$)', '\1tabelas.\2', 'g')
WHERE atalhos ~ '(receita\.(naturezas|fontes)|orcamento\.(funcoes|subfuncoes|programas|acoes|naturezas-despesa)|contratos\.apoio-)';
