-- Módulo de Perfis de acesso (pedido de Henrique, 20/12/2026): o Administrador cria perfis
-- e diz, para cada módulo ou tarefa do GRP, um de três níveis de acesso:
--   CONSULTA = apenas consulta
--   EDICAO   = consulta, inclusão e alteração
--   COMPLETO = acesso completo (também exclui, aprova, desfaz)
-- Sem linha em perfil_acesso = sem acesso ao módulo/tarefa.
-- Cada usuário (login do AD) recebe um ou mais perfis; vale o maior nível entre eles.

CREATE TABLE comum.perfil (
    id            BIGSERIAL     PRIMARY KEY,
    nome          VARCHAR(80)   NOT NULL,
    descricao     VARCHAR(300),
    codigo        VARCHAR(40),
    acesso_total  BOOLEAN       NOT NULL DEFAULT FALSE,
    criado_em     TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por    VARCHAR(100)  NOT NULL DEFAULT 'sistema',
    alterado_em   TIMESTAMPTZ,
    alterado_por  VARCHAR(100),
    versao        BIGINT        NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX ux_perfil_nome ON comum.perfil (lower(nome));
CREATE UNIQUE INDEX ux_perfil_codigo ON comum.perfil (codigo);

COMMENT ON TABLE comum.perfil IS 'Perfis de acesso do GRP: o que cada grupo de usuários pode fazer em cada módulo ou tarefa';
COMMENT ON COLUMN comum.perfil.codigo IS 'Nome do grupo/papel no login (AD/Keycloak) que dá este perfil automaticamente; opcional';
COMMENT ON COLUMN comum.perfil.acesso_total IS 'Perfil Administrador: acesso completo a tudo, inclusive módulos futuros; não pode ser alterado nem excluído';

CREATE TABLE comum.perfil_acesso (
    perfil_id  BIGINT       NOT NULL REFERENCES comum.perfil (id) ON DELETE CASCADE,
    area       VARCHAR(40)  NOT NULL,
    nivel      VARCHAR(20)  NOT NULL CHECK (nivel IN ('CONSULTA', 'EDICAO', 'COMPLETO')),
    PRIMARY KEY (perfil_id, area)
);
COMMENT ON TABLE comum.perfil_acesso IS 'Nível de acesso do perfil em cada módulo ou tarefa (sem linha = sem acesso)';

CREATE TABLE comum.usuario (
    id            BIGSERIAL     PRIMARY KEY,
    login         VARCHAR(100)  NOT NULL,
    nome          VARCHAR(150)  NOT NULL,
    ativo         BOOLEAN       NOT NULL DEFAULT TRUE,
    criado_em     TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por    VARCHAR(100)  NOT NULL DEFAULT 'sistema',
    alterado_em   TIMESTAMPTZ,
    alterado_por  VARCHAR(100),
    versao        BIGINT        NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX ux_usuario_login ON comum.usuario (lower(login));
COMMENT ON TABLE comum.usuario IS 'Usuários do GRP (login do AD) e seus perfis. Usuário inativo não acessa nada.';

CREATE TABLE comum.usuario_perfil (
    usuario_id  BIGINT  NOT NULL REFERENCES comum.usuario (id) ON DELETE CASCADE,
    perfil_id   BIGINT  NOT NULL REFERENCES comum.perfil (id),
    PRIMARY KEY (usuario_id, perfil_id)
);

-- Perfis padrão. Gestor e Operador repetem o que os perfis fixos faziam até a V27.
INSERT INTO comum.perfil (nome, descricao, codigo, acesso_total) VALUES
    ('Administrador', 'Pode fazer tudo no GRP, inclusive criar perfis e dar acesso aos usuários.', 'ADMINISTRADOR', TRUE),
    ('Consulta', 'Apenas consulta em todos os módulos, sem incluir, alterar ou excluir.', 'CONSULTA', FALSE),
    ('Operador de Contratos', 'Vê apenas o módulo de Contratos, com acesso completo dentro dele.', 'OPERADOR_CONTRATOS', FALSE),
    ('Gestor', 'Acesso completo aos módulos, sem as tarefas reservadas ao Administrador.', 'GESTOR', FALSE),
    ('Operador', 'Consulta, inclui e altera nos módulos (menos Orçamento), sem excluir.', 'OPERADOR', FALSE);

INSERT INTO comum.perfil_acesso (perfil_id, area, nivel)
SELECT p.id, a.area, 'CONSULTA'
  FROM comum.perfil p,
       (VALUES ('RECEITA'), ('ORCAMENTO'), ('CONTRATOS'), ('ATAS'), ('DESPESAS'), ('OBRAS'), ('FROTA')) AS a (area)
 WHERE p.codigo = 'CONSULTA';

INSERT INTO comum.perfil_acesso (perfil_id, area, nivel)
SELECT p.id, 'CONTRATOS', 'COMPLETO' FROM comum.perfil p WHERE p.codigo = 'OPERADOR_CONTRATOS';

INSERT INTO comum.perfil_acesso (perfil_id, area, nivel)
SELECT p.id, a.area, 'COMPLETO'
  FROM comum.perfil p,
       (VALUES ('RECEITA'), ('ORCAMENTO'), ('CONTRATOS'), ('ATAS'), ('DESPESAS'), ('OBRAS'), ('FROTA')) AS a (area)
 WHERE p.codigo = 'GESTOR';

INSERT INTO comum.perfil_acesso (perfil_id, area, nivel)
SELECT p.id, a.area, 'EDICAO'
  FROM comum.perfil p,
       (VALUES ('RECEITA'), ('CONTRATOS'), ('ATAS'), ('DESPESAS'), ('OBRAS'), ('FROTA')) AS a (area)
 WHERE p.codigo = 'OPERADOR';
