-- Fontes de recurso com a nomenclatura da Secretaria da Fazenda e Planejamento (Proposta Orçamentária Setorial de
-- 2027), a pedido de Henrique em 26/12/2026. O nome e o código passam a ter início, fim e histórico: a mudança
-- seguinte é feita em Tabelas > Fontes de recurso, sem alterar o código do sistema.

CREATE TABLE receita.nomenclatura_fonte (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    fonte_id      BIGINT       NOT NULL REFERENCES receita.fonte_recurso (id) ON DELETE CASCADE,
    codigo        VARCHAR(30)  NOT NULL,
    descricao     VARCHAR(300) NOT NULL,
    inicio        DATE         NOT NULL,
    fim           DATE,
    motivo        VARCHAR(500) NOT NULL,
    criado_em     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    criado_por    VARCHAR(100) NOT NULL,
    alterado_em   TIMESTAMPTZ,
    alterado_por  VARCHAR(100),
    versao        BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT ck_nomenclatura_fonte_periodo CHECK (fim IS NULL OR fim >= inicio),
    CONSTRAINT uq_nomenclatura_fonte_inicio UNIQUE (fonte_id, inicio)
);
-- Um só nome em aberto por fonte, e um código em aberto não se repete em outra fonte
CREATE UNIQUE INDEX uq_nomenclatura_fonte_aberta ON receita.nomenclatura_fonte (fonte_id) WHERE fim IS NULL;
CREATE UNIQUE INDEX uq_nomenclatura_fonte_codigo ON receita.nomenclatura_fonte (codigo) WHERE fim IS NULL;

INSERT INTO receita.nomenclatura_fonte (fonte_id, codigo, descricao, inicio, motivo, criado_por)
SELECT id, codigo, descricao, DATE '2000-01-01', 'Nome trazido do sistema anterior.', 'migracao'
FROM receita.fonte_recurso;

CREATE TEMPORARY TABLE nova_nomenclatura (atual VARCHAR(30), codigo VARCHAR(30), descricao VARCHAR(300)) ON COMMIT DROP;
INSERT INTO nova_nomenclatura VALUES
    ('150.010.001', '1.500.10', 'Recursos não Vinculados de Impostos'),
    ('175.930.066', '1.759.30', 'Recursos Vinculados a Fundos'),
    ('176.020.002', '1.760.20', 'Recursos de Emolumentos, Taxas e Custas');

-- A importação da LOA pode já ter criado a fonte com o código novo: nesse caso é ela que recebe o nome
CREATE TEMPORARY TABLE fonte_a_renomear ON COMMIT DROP AS
SELECT DISTINCT ON (m.codigo) f.id, m.codigo, m.descricao
FROM nova_nomenclatura m
JOIN receita.fonte_recurso f ON f.codigo IN (m.codigo, m.atual)
ORDER BY m.codigo, (f.codigo = m.codigo) DESC;

UPDATE receita.nomenclatura_fonte n SET fim = CURRENT_DATE - 1, alterado_em = now(), alterado_por = 'migracao'
FROM fonte_a_renomear r WHERE n.fonte_id = r.id;

INSERT INTO receita.nomenclatura_fonte (fonte_id, codigo, descricao, inicio, motivo, criado_por)
SELECT id, codigo, descricao, CURRENT_DATE,
       'Nomenclatura do demonstrativo da Proposta Orçamentária Setorial de 2027 (Secretaria da Fazenda e Planejamento, 30/07/2026).',
       'migracao'
FROM fonte_a_renomear;

-- Os filtros de receita que usam um código antigo passam a usar a fonte equivalente do demonstrativo
INSERT INTO receita.filtro_receita_item (filtro_id, fonte_id, natureza_id)
SELECT DISTINCT i.filtro_id, r.id, i.natureza_id
FROM receita.filtro_receita_item i
JOIN receita.fonte_recurso f ON f.id = i.fonte_id
JOIN (VALUES ('001.001.001', '1.500.10'), ('002.001.055', '1.760.20'), ('003.001.055', '1.760.20'),
             ('003.001.114', '1.759.30'), ('150.010.001', '1.500.10'), ('175.930.066', '1.759.30'),
             ('176.020.002', '1.760.20')) AS a (antigo, novo) ON a.antigo = f.codigo
JOIN fonte_a_renomear r ON r.codigo = a.novo
ON CONFLICT DO NOTHING;

-- Decisão de Henrique (26/12/2026): os códigos que não estão no demonstrativo saem do GRP. O que já foi usado em
-- lançamento, previsão ou orçamento não pode ser apagado sem mexer nesses registros: só fica inativo.
CREATE TEMPORARY TABLE fonte_fora ON COMMIT DROP AS
SELECT f.id, f.codigo, f.descricao,
       EXISTS (SELECT 1 FROM receita.arrecadacao x WHERE x.fonte_id = f.id)
       OR EXISTS (SELECT 1 FROM receita.previsao_receita x WHERE x.fonte_id = f.id)
       OR EXISTS (SELECT 1 FROM receita.natureza_fonte x WHERE x.fonte_id = f.id)
       OR EXISTS (SELECT 1 FROM orcamento.dotacao_inicial x WHERE x.fonte_id = f.id)
       OR EXISTS (SELECT 1 FROM orcamento.proposta_orcamentaria x WHERE x.fonte_id = f.id)
       OR EXISTS (SELECT 1 FROM orcamento.alteracao_item x WHERE x.fonte_id = f.id) AS usada
FROM receita.fonte_recurso f
WHERE f.id NOT IN (SELECT id FROM fonte_a_renomear);

DELETE FROM receita.filtro_receita_item WHERE fonte_id IN (SELECT id FROM fonte_fora);

INSERT INTO comum.evento_auditoria (ocorrido_em, usuario, modulo, tipo, objeto, tabela, registro_id, descricao, motivo)
SELECT now(), 'migracao', 'tabelas', CASE WHEN usada THEN 'ALTERACAO' ELSE 'EXCLUSAO' END, 'Fonte de recurso',
       'receita.fonte_recurso', CAST(id AS VARCHAR(40)),
       LEFT('Fonte de recurso nº ' || id || ' (' || codigo || ' - ' || descricao || ')', 500),
       CASE WHEN usada THEN 'Desativada' ELSE 'Excluída' END
       || ' porque não está no demonstrativo da Proposta Orçamentária Setorial de 2027.'
FROM fonte_fora
ORDER BY codigo;

UPDATE receita.fonte_recurso f
SET ativa = FALSE, versao = f.versao + 1, alterado_em = now(), alterado_por = 'migracao'
FROM fonte_fora x WHERE x.id = f.id AND x.usada AND f.ativa;

DELETE FROM receita.fonte_recurso WHERE id IN (SELECT id FROM fonte_fora WHERE NOT usada);

-- O nome e o código agora vêm só da tabela acima
ALTER TABLE receita.fonte_recurso DROP COLUMN codigo, DROP COLUMN descricao;
