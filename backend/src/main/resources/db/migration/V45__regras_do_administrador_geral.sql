-- O que o Administrador Geral pode liberar e o tamanho mínimo da justificativa passam a ser regras ajustáveis
-- (padrão pedido por Henrique em 25/12/2026). As linhas iniciais mantêm o que já valia.
INSERT INTO comum.regra_vigencia (regra, valor, inicio, motivo, criado_por) VALUES
    ('GERAL_JUSTIFICATIVA_MINIMA', '10', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('GERAL_PAGAMENTO_SEM_ATESTE', 'PERMITE', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('GERAL_DOCUMENTO_COM_MOVIMENTO', 'PERMITE', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('GERAL_EXCLUSAO_EM_CADEIA', 'PERMITE', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('GERAL_EMPENHO_COM_NOTA', 'PERMITE', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('GERAL_SALDO_DOTACAO', 'PERMITE', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('GERAL_CONTRATO_ENCERRADO', 'PERMITE', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('GERAL_ATESTE_PAGO', 'PERMITE', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('GERAL_PROCESSO_DECIDIDO', 'PERMITE', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('GERAL_EXCLUSAO_CONTRATO', 'PERMITE', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('GERAL_MES_FECHADO', 'PERMITE', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('GERAL_RECEITA_ESTORNADA', 'PERMITE', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('GERAL_RECEITA_LANCADA', 'PERMITE', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('GERAL_EXCLUSAO_PREVISAO', 'PERMITE', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('GERAL_LOA_PUBLICADA', 'PERMITE', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('GERAL_ALTERACAO_EFETIVADA', 'PERMITE', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('GERAL_LICITACAO_ENCERRADA', 'PERMITE', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('GERAL_LICITACAO_FORA_DA_PREPARATORIA', 'PERMITE', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('GERAL_EXCLUSAO_LICITACAO', 'PERMITE', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('GERAL_PNCP_PUBLICADO', 'PERMITE', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao');
