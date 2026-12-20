-- Tipos de aditivo: a mesma lista de 17 do sistema atual (pedido de Henrique, 20/12/2026).
-- A carga da V10 tinha 12 deles e 2 descrições supostas, que saem (ou ficam inativas, se algum aditivo já usa).

INSERT INTO contratos.item_apoio (tipo, descricao, criado_por)
SELECT 'TIPO_ADITIVO', d, 'carga-inicial'
  FROM (VALUES ('Reajustamento de preços'),
               ('Redução de valor e prorrogação de parceria'),
               ('Redução de valor por supressão de itens, lotes ou itens de lotes'),
               ('Redução de valor por supressão de quantitativo'),
               ('Substituição de garantia de execução')) AS novos (d)
 WHERE NOT EXISTS (SELECT 1 FROM contratos.item_apoio i
                    WHERE i.tipo = 'TIPO_ADITIVO' AND lower(i.descricao) = lower(novos.d));

UPDATE contratos.item_apoio i
   SET ativo = FALSE
 WHERE i.tipo = 'TIPO_ADITIVO'
   AND i.descricao IN ('Acréscimo de valor e prorrogação do prazo contratual', 'Supressão de valor')
   AND EXISTS (SELECT 1 FROM contratos.aditivo a WHERE a.tipo_aditivo_id = i.id);

DELETE FROM contratos.item_apoio i
 WHERE i.tipo = 'TIPO_ADITIVO'
   AND i.descricao IN ('Acréscimo de valor e prorrogação do prazo contratual', 'Supressão de valor')
   AND NOT EXISTS (SELECT 1 FROM contratos.aditivo a WHERE a.tipo_aditivo_id = i.id);
