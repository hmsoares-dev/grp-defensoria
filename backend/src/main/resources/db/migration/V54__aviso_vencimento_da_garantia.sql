-- Aviso de vencimento da garantia dos contratos.
-- Validade da apólice, da fiança ou do título. Vazia quando a garantia não tem prazo (caução em dinheiro) ou quando
-- ainda não foi informada: nesses casos não há aviso.
ALTER TABLE contratos.contrato ADD COLUMN garantia_data_validade DATE;
ALTER TABLE contratos.aditivo ADD COLUMN garantia_data_validade DATE;

-- Nem toda garantia é devolvida (o seguro garantia, por exemplo): a data de devolução só existe quando há devolução.
ALTER TABLE contratos.contrato ADD COLUMN garantia_com_devolucao BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE contratos.aditivo ADD COLUMN garantia_com_devolucao BOOLEAN NOT NULL DEFAULT FALSE;
UPDATE contratos.contrato SET garantia_com_devolucao = TRUE WHERE garantia_data_devolucao IS NOT NULL;
UPDATE contratos.aditivo SET garantia_com_devolucao = TRUE WHERE garantia_data_devolucao IS NOT NULL;
ALTER TABLE contratos.contrato ADD CONSTRAINT ck_contrato_garantia_devolucao
    CHECK (garantia_com_devolucao OR garantia_data_devolucao IS NULL);
ALTER TABLE contratos.aditivo ADD CONSTRAINT ck_aditivo_garantia_devolucao
    CHECK (garantia_com_devolucao OR garantia_data_devolucao IS NULL);

-- Dias de cada faixa: próprios da garantia, começando com os mesmos números do vencimento do contrato.
INSERT INTO comum.regra_vigencia (regra, valor, inicio, motivo, criado_por) VALUES
    ('GARANTIA_AVISO_VENCIMENTO_1', '30', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('GARANTIA_AVISO_VENCIMENTO_2', '75', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('GARANTIA_AVISO_VENCIMENTO_3', '120', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('GARANTIA_AVISO_VENCIMENTO_4', '150', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao');
