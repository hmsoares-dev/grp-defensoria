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

-- "descricao" vazia mantém a que existe. As que começam com 2 (superávit) e a 1.799.20 não estão no demonstrativo:
-- só o código segue o mesmo padrão, e o superávit usa o nome da fonte correspondente.
CREATE TEMPORARY TABLE nova_nomenclatura (atual VARCHAR(30), codigo VARCHAR(30), descricao VARCHAR(300)) ON COMMIT DROP;
INSERT INTO nova_nomenclatura VALUES
    ('150.010.001', '1.500.10', 'Recursos não Vinculados de Impostos'),
    ('175.930.066', '1.759.30', 'Recursos Vinculados a Fundos'),
    ('176.020.002', '1.760.20', 'Recursos de Emolumentos, Taxas e Custas'),
    ('179.920.007', '1.799.20', NULL),
    ('250.010.001', '2.500.10', 'Recursos não Vinculados de Impostos - Superávit financeiro'),
    ('275.930.066', '2.759.30', 'Recursos Vinculados a Fundos - Superávit financeiro'),
    ('276.020.002', '2.760.20', 'Recursos de Emolumentos, Taxas e Custas - Superávit financeiro'),
    ('279.920.007', '2.799.20', NULL);

-- A importação da LOA pode já ter criado a fonte com o código novo: nesse caso é ela que recebe o nome
CREATE TEMPORARY TABLE fonte_a_renomear ON COMMIT DROP AS
SELECT DISTINCT ON (m.codigo) f.id, m.codigo, COALESCE(m.descricao, f.descricao) AS descricao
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

-- Os códigos antigos que têm equivalente saem das escolhas, se não estiverem no orçamento nem na previsão
CREATE TEMPORARY TABLE codigo_antigo (antigo VARCHAR(30), novo VARCHAR(30)) ON COMMIT DROP;
INSERT INTO codigo_antigo VALUES
    ('001.001.001', '1.500.10'), ('002.001.055', '1.760.20'), ('003.001.055', '1.760.20'),
    ('003.001.114', '1.759.30'), ('002.002.541', '1.799.20'), ('041.001.001', '2.500.10'),
    ('042.001.055', '2.760.20'), ('043.001.114', '2.759.30');
-- Quando a importação já tinha criado o código novo, a de 9 números equivalente também é antiga
INSERT INTO codigo_antigo SELECT atual, codigo FROM nova_nomenclatura;

UPDATE receita.fonte_recurso f
SET ativa = FALSE, versao = f.versao + 1, alterado_em = now(), alterado_por = 'migracao'
FROM receita.nomenclatura_fonte n
JOIN codigo_antigo a ON a.antigo = n.codigo
WHERE n.fonte_id = f.id AND n.fim IS NULL AND f.ativa
  AND NOT EXISTS (SELECT 1 FROM receita.previsao_receita x WHERE x.fonte_id = f.id)
  AND NOT EXISTS (SELECT 1 FROM orcamento.dotacao_inicial x WHERE x.fonte_id = f.id)
  AND NOT EXISTS (SELECT 1 FROM orcamento.proposta_orcamentaria x WHERE x.fonte_id = f.id)
  AND NOT EXISTS (SELECT 1 FROM orcamento.alteracao_item x WHERE x.fonte_id = f.id);

-- Os filtros de receita que usam um código antigo passam a pegar também a fonte nova equivalente
INSERT INTO receita.filtro_receita_item (filtro_id, fonte_id, natureza_id)
SELECT DISTINCT i.filtro_id, novo.fonte_id, i.natureza_id
FROM receita.filtro_receita_item i
JOIN receita.nomenclatura_fonte velho ON velho.fonte_id = i.fonte_id AND velho.fim IS NULL
JOIN codigo_antigo a ON a.antigo = velho.codigo
JOIN receita.nomenclatura_fonte novo ON novo.codigo = a.novo AND novo.fim IS NULL
ON CONFLICT DO NOTHING;

-- O nome e o código agora vêm só da tabela acima
ALTER TABLE receita.fonte_recurso DROP COLUMN codigo, DROP COLUMN descricao;
