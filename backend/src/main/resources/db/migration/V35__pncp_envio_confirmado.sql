-- Envio ao PNCP sem perder o que o portal já aceitou: cada chamada é gravada ANTES de sair (ENVIANDO) e
-- atualizada com a resposta. Se a conexão cair depois do envio, a chamada fica INCERTO até alguém conferir
-- no portal se o PNCP recebeu; enquanto isso, nada mais do mesmo PCA ou processo é enviado.
ALTER TABLE licitacoes.envio_pncp ADD COLUMN situacao VARCHAR(15);
UPDATE licitacoes.envio_pncp SET situacao = CASE WHEN sucesso THEN 'CONCLUIDO' ELSE 'RECUSADO' END;
ALTER TABLE licitacoes.envio_pncp ALTER COLUMN situacao SET NOT NULL;
ALTER TABLE licitacoes.envio_pncp ADD CONSTRAINT ck_envio_pncp_situacao
    CHECK (situacao IN ('ENVIANDO', 'CONCLUIDO', 'RECUSADO', 'INCERTO', 'NAO_RECEBIDO'));

ALTER TABLE licitacoes.envio_pncp ADD COLUMN alvo VARCHAR(40);
ALTER TABLE licitacoes.envio_pncp ADD COLUMN versao_alvo BIGINT;
COMMENT ON COLUMN licitacoes.envio_pncp.alvo IS 'O que a chamada publica: PCA, PCA_ITENS, PCA_ITEM:id, COMPRA:arquivo, COMPRA_DADOS, ARQUIVO:id ou ITEM:id';
COMMENT ON COLUMN licitacoes.envio_pncp.versao_alvo IS 'Versão do registro enviado; se mudou durante o envio, continua pendente';

-- Só uma chamada em aberto por PCA e por processo (duas pessoas clicando em Enviar ao mesmo tempo)
CREATE UNIQUE INDEX uq_envio_pncp_aberto_pca ON licitacoes.envio_pncp (pca_id)
    WHERE pca_id IS NOT NULL AND situacao IN ('ENVIANDO', 'INCERTO');
CREATE UNIQUE INDEX uq_envio_pncp_aberto_processo ON licitacoes.envio_pncp (processo_id)
    WHERE processo_id IS NOT NULL AND situacao IN ('ENVIANDO', 'INCERTO');
