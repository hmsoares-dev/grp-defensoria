-- Remanejamento e crédito por anulação de dotações tiram e põem o mesmo valor em cada fonte de recurso.
-- Quando a norma permite trocar a fonte, quem efetiva justifica, e a justificativa fica guardada na alteração.
ALTER TABLE orcamento.alteracao_orcamentaria ADD COLUMN justificativa_fontes VARCHAR(500);

COMMENT ON COLUMN orcamento.alteracao_orcamentaria.justificativa_fontes IS
    'Por que a alteração foi efetivada com fontes diferentes entre reduções e acréscimos; vazia quando as fontes batem';
