-- Pagamento só com a fatura atestada, no contrato e na despesa sem contrato (pedido de Henrique, 25/12/2026).

-- 1) Ateste também na despesa sem contrato: pertence a um contrato ou a uma despesa.
--    A despesa não tem gestor nem fiscal designado: quem atesta é informado por nome e cargo.
ALTER TABLE contratos.ateste ALTER COLUMN contrato_id DROP NOT NULL;
ALTER TABLE contratos.ateste ADD COLUMN despesa_id BIGINT REFERENCES contratos.despesa_sem_contrato (id);
ALTER TABLE contratos.ateste ADD COLUMN atestante VARCHAR(200);
ALTER TABLE contratos.ateste ADD CONSTRAINT ck_ateste_dono CHECK (num_nonnulls(contrato_id, despesa_id) = 1);
ALTER TABLE contratos.ateste ADD CONSTRAINT uq_ateste_documento_despesa UNIQUE (despesa_id, tipo_documento, numero_documento);
COMMENT ON COLUMN contratos.ateste.atestante IS 'Nome e cargo de quem atestou a despesa sem contrato';

-- 2) Cada pagamento aponta para o ateste. Fica vazio só nos pagamentos anteriores a esta regra.
ALTER TABLE contratos.pagamento ADD COLUMN ateste_id BIGINT REFERENCES contratos.ateste (id);
CREATE INDEX ix_pagamento_ateste ON contratos.pagamento (ateste_id);
COMMENT ON COLUMN contratos.pagamento.ateste_id IS 'Ateste da fatura paga; obrigatório nos pagamentos desde a V40';

-- 3) Pagamentos já registrados do mesmo documento, para a fatura não aparecer como ainda a pagar
UPDATE contratos.pagamento g
   SET ateste_id = a.id
  FROM contratos.programacao_desembolso p
  JOIN contratos.nota_lancamento n ON n.id = p.nota_lancamento_id
  JOIN contratos.empenho e ON e.id = n.empenho_id
  JOIN contratos.ateste a ON a.contrato_id = e.contrato_id
 WHERE p.id = g.programacao_desembolso_id
   AND a.tipo_documento = g.tipo_documento
   AND a.numero_documento = g.numero_documento;
