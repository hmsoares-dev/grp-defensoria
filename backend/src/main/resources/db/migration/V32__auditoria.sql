-- Painel de Auditoria Unificada (pedido de Henrique, 21/12/2026): consulta para o Controle Interno e a
-- Corregedoria com tudo o que mudou no GRP, de todos os módulos, num lugar só:
--   inclusões, alterações (campo, valor antes e depois), estornos, exclusões lógicas, exclusões
--   definitivas e mudanças de perfil e de acesso dos usuários (comum.usuario_perfil / comum.perfil_acesso).
-- A trilha é só de inclusão: o GRP nunca altera nem apaga um evento.

CREATE TABLE comum.evento_auditoria (
    id            BIGSERIAL     PRIMARY KEY,
    ocorrido_em   TIMESTAMPTZ   NOT NULL,
    usuario       VARCHAR(100)  NOT NULL,
    modulo        VARCHAR(40)   NOT NULL,
    tipo          VARCHAR(20)   NOT NULL
                  CHECK (tipo IN ('INCLUSAO', 'ALTERACAO', 'ESTORNO', 'EXCLUSAO_LOGICA', 'EXCLUSAO', 'ACESSO')),
    objeto        VARCHAR(80)   NOT NULL,
    tabela        VARCHAR(80)   NOT NULL,
    registro_id   VARCHAR(40),
    descricao     VARCHAR(500)  NOT NULL,
    motivo        VARCHAR(2000),
    alteracoes    TEXT,
    origem        VARCHAR(10)   NOT NULL DEFAULT 'GRP' CHECK (origem IN ('GRP', 'HISTORICO'))
);

COMMENT ON TABLE comum.evento_auditoria IS 'Trilha de auditoria unificada do GRP (só inclusão; consulta no Painel de Auditoria)';
COMMENT ON COLUMN comum.evento_auditoria.modulo IS 'Chave do módulo do GRP (receita, contratos, perfis...)';
COMMENT ON COLUMN comum.evento_auditoria.objeto IS 'O que foi mexido, para leitura: Receita arrecadada, Contrato, Perfil...';
COMMENT ON COLUMN comum.evento_auditoria.tabela IS 'Tabela do banco do registro mexido (esquema.tabela)';
COMMENT ON COLUMN comum.evento_auditoria.alteracoes IS 'Lista JSON de {campo, antes, depois} com os campos que mudaram';
COMMENT ON COLUMN comum.evento_auditoria.origem IS 'GRP = gravado na hora; HISTORICO = recuperado dos registros antigos ao criar a trilha';

CREATE INDEX ix_evento_auditoria_data ON comum.evento_auditoria (ocorrido_em DESC, id DESC);
CREATE INDEX ix_evento_auditoria_usuario ON comum.evento_auditoria (lower(usuario), ocorrido_em DESC);
CREATE INDEX ix_evento_auditoria_modulo ON comum.evento_auditoria (modulo, ocorrido_em DESC);
CREATE INDEX ix_evento_auditoria_registro ON comum.evento_auditoria (tabela, registro_id);

-- Histórico que já estava guardado antes da trilha existir: estornos e exclusões da receita e
-- anexos desativados (contratos, despesas e atas). O resto começa a ser registrado a partir de agora.
INSERT INTO comum.evento_auditoria (ocorrido_em, usuario, modulo, tipo, objeto, tabela, registro_id, descricao, motivo, origem)
SELECT a.estornado_em, a.estornado_por, 'receita', 'ESTORNO', 'Receita arrecadada', 'receita.arrecadacao',
       CAST(a.id AS VARCHAR(40)),
       'Receita arrecadada nº ' || a.id || COALESCE(' (documento ' || a.numero_documento || ')', ''),
       a.motivo_estorno, 'HISTORICO'
  FROM receita.arrecadacao a
 WHERE a.estornado_em IS NOT NULL AND a.estornado_por IS NOT NULL;

INSERT INTO comum.evento_auditoria (ocorrido_em, usuario, modulo, tipo, objeto, tabela, registro_id, descricao, motivo, origem)
SELECT a.excluido_em, a.excluido_por, 'receita', 'EXCLUSAO_LOGICA', 'Receita arrecadada', 'receita.arrecadacao',
       CAST(a.id AS VARCHAR(40)),
       'Receita arrecadada nº ' || a.id || COALESCE(' (documento ' || a.numero_documento || ')', ''),
       a.motivo_exclusao, 'HISTORICO'
  FROM receita.arrecadacao a
 WHERE a.situacao = 'EXCLUIDA';

INSERT INTO comum.evento_auditoria (ocorrido_em, usuario, modulo, tipo, objeto, tabela, registro_id, descricao, origem)
SELECT x.desativado_em, x.desativado_por,
       CASE WHEN x.ata_id IS NOT NULL THEN 'atas' WHEN x.despesa_id IS NOT NULL THEN 'despesas' ELSE 'contratos' END,
       'EXCLUSAO_LOGICA', 'Anexo', 'contratos.anexo', CAST(x.id AS VARCHAR(40)),
       'Anexo nº ' || x.id || ' (' || x.titulo || ')', 'HISTORICO'
  FROM contratos.anexo x
 WHERE x.ativo = FALSE AND x.desativado_em IS NOT NULL AND x.desativado_por IS NOT NULL;

-- Perfil padrão para quem audita: consulta tudo e vê o Painel de Auditoria. O Administrador já vê tudo.
INSERT INTO comum.perfil (nome, descricao, codigo, acesso_total) VALUES
    ('Controle Interno e Corregedoria',
     'Apenas consulta em todos os módulos e acesso ao Painel de Auditoria Unificada.', 'AUDITORIA', FALSE);

INSERT INTO comum.perfil_acesso (perfil_id, area, nivel)
SELECT p.id, a.area, 'CONSULTA'
  FROM comum.perfil p,
       (VALUES ('RECEITA'), ('ORCAMENTO'), ('CONTRATOS'), ('ATAS'), ('DESPESAS'), ('OBRAS'), ('FROTA'), ('IMOVEIS'),
               ('TABELAS'), ('AUDITORIA')) AS a (area)
 WHERE p.codigo = 'AUDITORIA';
