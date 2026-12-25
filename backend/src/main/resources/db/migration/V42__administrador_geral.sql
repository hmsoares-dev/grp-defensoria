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

-- Licitação já publicada no PNCP pode mudar (só o Administrador Geral): o GRP precisa saber o que o portal já tem de
-- cada item, para incluir, retificar ou cancelar
ALTER TABLE licitacoes.processo_item ADD COLUMN pncp_enviado BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE licitacoes.processo_item ADD COLUMN pncp_dados_pendentes BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE licitacoes.processo_item ADD COLUMN pncp_resultado_sequencial INTEGER;
COMMENT ON COLUMN licitacoes.processo_item.pncp_enviado IS 'O item está na contratação publicada no PNCP';
COMMENT ON COLUMN licitacoes.processo_item.pncp_dados_pendentes IS 'Os dados do item mudaram depois de publicados';
COMMENT ON COLUMN licitacoes.processo_item.pncp_resultado_sequencial IS 'Número do resultado (vencedor) do item no PNCP';
-- Até aqui os itens iam todos na primeira publicação, e cada um tinha no máximo um resultado, o primeiro
UPDATE licitacoes.processo_item i SET pncp_enviado = TRUE,
       pncp_resultado_sequencial = CASE WHEN i.situacao = 'HOMOLOGADO' AND i.pncp_resultado_enviado THEN 1 END
FROM licitacoes.processo p WHERE p.id = i.processo_id AND p.pncp_sequencial IS NOT NULL;
COMMENT ON COLUMN licitacoes.envio_pncp.alvo IS 'O que a chamada publica ou exclui: PCA, PCA_ITENS, PCA_ITEM:id, PCA_EXCLUIR, COMPRA:arquivo, COMPRA_DADOS, COMPRA_EXCLUIR, ARQUIVO:id, ARQUIVO_EXCLUIR:id, ITEM_NOVO:id, ITEM_DADOS:id, ITEM_CANCELA:id ou ITEM:id';
