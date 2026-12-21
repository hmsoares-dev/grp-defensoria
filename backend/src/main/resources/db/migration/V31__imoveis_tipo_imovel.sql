-- Tipo do imóvel (próprio, cedido, alugado e outros) passa a vir da tabela de apoio, mantida em Tabelas.
-- Cada tipo diz como a Defensoria ocupa o imóvel ("natureza"), que decide os campos e os avisos
-- (locador e contrato de locação para alugado; termo e fim da cessão para cedido).

ALTER TABLE imoveis.item_apoio DROP CONSTRAINT item_apoio_tipo_check;
ALTER TABLE imoveis.item_apoio ADD CONSTRAINT item_apoio_tipo_check
    CHECK (tipo IN ('REGIONAL', 'CARACTERISTICA', 'CATEGORIA_GASTO', 'TIPO_DOCUMENTO', 'TIPO_SERVICO',
                    'TIPO_CONTRATO', 'TIPO_IMOVEL'));

ALTER TABLE imoveis.item_apoio ADD COLUMN natureza VARCHAR(10)
    CHECK (natureza IN ('PROPRIO', 'CEDIDO', 'ALUGADO'));
ALTER TABLE imoveis.item_apoio ADD CONSTRAINT ck_item_apoio_natureza
    CHECK ((tipo = 'TIPO_IMOVEL') = (natureza IS NOT NULL));
COMMENT ON COLUMN imoveis.item_apoio.natureza IS 'Só nos tipos de imóvel: funciona como próprio, cedido ou alugado';

INSERT INTO imoveis.item_apoio (tipo, codigo, descricao, natureza, criado_por) VALUES
    ('TIPO_IMOVEL', 'PROPRIO', 'Próprio', 'PROPRIO', 'carga-inicial'),
    ('TIPO_IMOVEL', 'CEDIDO', 'Cedido', 'CEDIDO', 'carga-inicial'),
    ('TIPO_IMOVEL', 'ALUGADO', 'Alugado', 'ALUGADO', 'carga-inicial');

ALTER TABLE imoveis.imovel ADD COLUMN tipo_imovel_id BIGINT REFERENCES imoveis.item_apoio (id);
UPDATE imoveis.imovel i SET tipo_imovel_id = a.id
  FROM imoveis.item_apoio a WHERE a.tipo = 'TIPO_IMOVEL' AND a.codigo = i.ocupacao;
ALTER TABLE imoveis.imovel ALTER COLUMN tipo_imovel_id SET NOT NULL;
CREATE INDEX ix_imovel_tipo ON imoveis.imovel (tipo_imovel_id);
COMMENT ON COLUMN imoveis.imovel.ocupacao IS 'Natureza do tipo do imóvel (copiada do tipo ao salvar)';
