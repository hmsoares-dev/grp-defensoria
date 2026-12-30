-- Busca automática de preços, preenchimento por CNPJ e CEP e leitura da nota fiscal.

-- O envio da nota passa a ter até dois arquivos: o PDF e o XML.
ALTER TABLE portal.arquivo_envio
    ADD COLUMN tipo VARCHAR(3) NOT NULL DEFAULT 'PDF' CHECK (tipo IN ('PDF', 'XML'));
ALTER TABLE portal.arquivo_envio ALTER COLUMN tipo DROP DEFAULT;
ALTER TABLE portal.arquivo_envio DROP CONSTRAINT arquivo_envio_envio_id_key;
ALTER TABLE portal.arquivo_envio ADD CONSTRAINT ux_arquivo_envio_tipo UNIQUE (envio_id, tipo);

ALTER TABLE portal.envio ADD COLUMN divergencias VARCHAR(2000);
COMMENT ON COLUMN portal.envio.divergencias IS
    'O que o XML da nota, ou o PDF quando não há XML, tem de diferente do que o fornecedor informou no envio, uma diferença por linha; vazio se não houve diferença no que foi lido';

INSERT INTO comum.regra_vigencia (regra, valor, inicio, motivo, criado_por) VALUES
    ('CONSULTA_CNPJ', 'PERMITE', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('CONSULTA_CEP', 'PERMITE', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('LEITURA_NOTA_PDF', 'PERMITE', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('LICITACAO_PRECOS_ABRANGENCIA', 'SP_E_BRASIL', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('LICITACAO_PRECOS_MAXIMO', '100', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('PORTAL_XML_NOTA', 'OPCIONAL', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('PORTAL_XML_DIVERGENTE', 'AVISO', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao');
