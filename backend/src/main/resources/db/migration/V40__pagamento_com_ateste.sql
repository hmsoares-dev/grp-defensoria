-- Pagamento de contrato só com a fatura atestada: cada pagamento aponta para o ateste.
-- Fica vazio na despesa sem contrato (não tem ateste) e nos pagamentos de contrato anteriores a esta regra.
ALTER TABLE contratos.pagamento ADD COLUMN ateste_id BIGINT REFERENCES contratos.ateste (id);
CREATE INDEX ix_pagamento_ateste ON contratos.pagamento (ateste_id);
COMMENT ON COLUMN contratos.pagamento.ateste_id IS 'Ateste da fatura paga; obrigatório nos pagamentos de contrato desde a V40';

-- Pagamentos já registrados do mesmo documento, para a fatura não aparecer como ainda a pagar
UPDATE contratos.pagamento g
   SET ateste_id = a.id
  FROM contratos.programacao_desembolso p
  JOIN contratos.nota_lancamento n ON n.id = p.nota_lancamento_id
  JOIN contratos.empenho e ON e.id = n.empenho_id
  JOIN contratos.ateste a ON a.contrato_id = e.contrato_id
 WHERE p.id = g.programacao_desembolso_id
   AND a.tipo_documento = g.tipo_documento
   AND a.numero_documento = g.numero_documento;
