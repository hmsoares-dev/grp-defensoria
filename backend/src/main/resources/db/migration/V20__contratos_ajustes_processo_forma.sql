-- Ajustes pedidos em 2026-12-19 no cadastro de contratos:
-- processo administrativo no formato AAAA/NNNNNNN, sem "processo piloto" nem "processo de pagamento",
-- e forma de contratação separando Dispensa de Inexigibilidade (contratos e atas de registro de preço).

-- 1) Processo administrativo: "14587/2026" vira "2026/0014587"; o que já estiver no formato fica igual.
UPDATE contratos.contrato
   SET processo_administrativo = split_part(processo_administrativo, '/', 2) || '/'
                                 || lpad(split_part(processo_administrativo, '/', 1), 7, '0')
 WHERE processo_administrativo ~ '^[0-9]{1,7}/[0-9]{4}$';

-- 2) Campos retirados do contrato
ALTER TABLE contratos.contrato DROP COLUMN processo_piloto;
ALTER TABLE contratos.contrato DROP COLUMN processo_pagamento;

-- 3) Forma de contratação: Licitação, Dispensa ou Inexigibilidade
ALTER TABLE contratos.contrato DROP CONSTRAINT contrato_forma_contratacao_check;
ALTER TABLE contratos.ata_registro_preco DROP CONSTRAINT ata_registro_preco_forma_contratacao_check;

UPDATE contratos.contrato c
   SET forma_contratacao = CASE WHEN EXISTS (
            SELECT 1 FROM contratos.item_apoio i
             WHERE i.id IN (c.modalidade_id, c.fundamentacao_id, c.dispositivo_legal_id)
               AND lower(i.descricao) LIKE '%inexig%')
        THEN 'INEXIGIBILIDADE' ELSE 'DISPENSA' END
 WHERE forma_contratacao = 'DISPENSA_INEXIGIBILIDADE';

UPDATE contratos.ata_registro_preco a
   SET forma_contratacao = CASE WHEN EXISTS (
            SELECT 1 FROM contratos.item_apoio i
             WHERE i.id IN (a.modalidade_id, a.fundamentacao_id)
               AND lower(i.descricao) LIKE '%inexig%')
        THEN 'INEXIGIBILIDADE' ELSE 'DISPENSA' END
 WHERE forma_contratacao = 'DISPENSA_INEXIGIBILIDADE';

ALTER TABLE contratos.contrato ADD CONSTRAINT contrato_forma_contratacao_check
    CHECK (forma_contratacao IN ('LICITACAO', 'DISPENSA', 'INEXIGIBILIDADE'));
ALTER TABLE contratos.ata_registro_preco ADD CONSTRAINT ata_registro_preco_forma_contratacao_check
    CHECK (forma_contratacao IN ('LICITACAO', 'DISPENSA', 'INEXIGIBILIDADE'));
