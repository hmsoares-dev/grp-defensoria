-- Administrador Geral (pedido de Henrique, 25/12/2026): perfil super-restrito, acima do Administrador e do Master,
-- que passa por cima das travas do GRP (pagar sem ateste, alterar e excluir empenho já liquidado, mexer em mês
-- fechado...), sempre com justificativa. Cada liberação fica na trilha de auditoria, que continua imutável.

ALTER TABLE comum.perfil ADD COLUMN administrador_geral BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE comum.perfil ADD CONSTRAINT ck_perfil_administrador_geral
    CHECK (NOT administrador_geral OR (acesso_total AND codigo IS NULL));
CREATE UNIQUE INDEX uk_perfil_administrador_geral ON comum.perfil (administrador_geral) WHERE administrador_geral;
COMMENT ON COLUMN comum.perfil.administrador_geral IS
    'Passa por cima das travas do GRP, com justificativa. Sem código: não pode ser ganho por grupo do login.';

-- Se alguém já criou um perfil com este nome, ele continua valendo com outro nome
UPDATE comum.perfil SET nome = 'Administrador Geral (anterior)' WHERE lower(nome) = 'administrador geral';

INSERT INTO comum.perfil (nome, descricao, codigo, acesso_total, administrador_geral) VALUES
    ('Administrador Geral',
     'Acesso super-restrito: além do acesso completo, passa por cima das travas do GRP, sempre com justificativa registrada na Auditoria.',
     NULL, TRUE, TRUE);

-- Novo tipo de evento: uso do Administrador Geral para passar por cima de uma trava
ALTER TABLE comum.evento_auditoria DROP CONSTRAINT evento_auditoria_tipo_check;
ALTER TABLE comum.evento_auditoria ADD CONSTRAINT evento_auditoria_tipo_check
    CHECK (tipo IN ('INCLUSAO', 'ALTERACAO', 'ESTORNO', 'EXCLUSAO_LOGICA', 'EXCLUSAO', 'ACESSO', 'LIBERACAO'));
