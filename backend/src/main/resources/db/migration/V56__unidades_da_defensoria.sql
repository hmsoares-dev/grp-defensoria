-- Unidades da Defensoria passa a ser um módulo próprio, com um cadastro só para o GRP inteiro (pedido de Henrique,
-- 28/12/2026). Até aqui havia três: a lista do portal, as unidades da Frota e as regionais dos Imóveis.
CREATE SCHEMA IF NOT EXISTS unidades;

-- A Regional é cadastrada do mesmo jeito que a Unidade (nome, endereço e histórico), só marcada como Regional.
CREATE TABLE unidades.unidade (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    codigo        VARCHAR(30)  NOT NULL UNIQUE,
    regional      BOOLEAN      NOT NULL DEFAULT FALSE,
    no_portal     BOOLEAN      NOT NULL DEFAULT TRUE,
    criado_em     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    criado_por    VARCHAR(100) NOT NULL,
    alterado_em   TIMESTAMPTZ,
    alterado_por  VARCHAR(100),
    versao        BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT ck_unidade_regional_fora_do_portal CHECK (NOT (regional AND no_portal))
);
COMMENT ON COLUMN unidades.unidade.codigo IS 'Criado a partir do nome e nunca muda; é o que o envio do portal guarda';
COMMENT ON COLUMN unidades.unidade.no_portal IS 'O fornecedor pode escolher esta Unidade ao enviar a nota fiscal';

-- Os dados da Unidade em cada época. Mudar de endereço, de nome ou de Regional abre um período novo.
CREATE TABLE unidades.periodo_unidade (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    unidade_id    BIGINT       NOT NULL REFERENCES unidades.unidade (id) ON DELETE CASCADE,
    inicio        DATE         NOT NULL,
    fim           DATE,
    motivo        VARCHAR(500) NOT NULL,
    motivo_fim    VARCHAR(500),
    nome          VARCHAR(300) NOT NULL,
    sigla         VARCHAR(20),
    tipo          VARCHAR(30),
    regional_id   BIGINT       REFERENCES unidades.unidade (id),
    superior_id   BIGINT       REFERENCES unidades.unidade (id),
    cep           VARCHAR(9),
    logradouro    VARCHAR(300),
    numero        VARCHAR(20),
    complemento   VARCHAR(100),
    bairro        VARCHAR(100),
    municipio     VARCHAR(100),
    uf            VARCHAR(2)   NOT NULL DEFAULT 'SP',
    observacao    VARCHAR(2000),
    criado_em     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    criado_por    VARCHAR(100) NOT NULL,
    alterado_em   TIMESTAMPTZ,
    alterado_por  VARCHAR(100),
    versao        BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT ck_periodo_unidade_datas CHECK (fim >= inicio),
    CONSTRAINT ck_periodo_unidade_regional CHECK (regional_id IS NULL OR superior_id IS NULL),
    CONSTRAINT ck_periodo_unidade_superior CHECK (superior_id <> unidade_id AND regional_id <> unidade_id),
    CONSTRAINT uq_periodo_unidade_inicio UNIQUE (unidade_id, inicio)
);
CREATE UNIQUE INDEX uq_periodo_unidade_aberto ON unidades.periodo_unidade (unidade_id) WHERE fim IS NULL;
CREATE INDEX ix_periodo_unidade_regional ON unidades.periodo_unidade (regional_id);
CREATE INDEX ix_periodo_unidade_superior ON unidades.periodo_unidade (superior_id);
COMMENT ON COLUMN unidades.periodo_unidade.motivo_fim IS 'Só quando a Unidade deixou de ser usada; vazio quando só mudou';
COMMENT ON COLUMN unidades.periodo_unidade.tipo IS 'Lista TIPO_UNIDADE (Tabelas); vazio na Regional';
COMMENT ON COLUMN unidades.periodo_unidade.superior_id IS 'Unidade dentro da qual esta fica';
COMMENT ON COLUMN unidades.periodo_unidade.regional_id IS 'Vazio quando há Unidade superior: a Regional é a dela';

-- ---------- O que já existia ----------

-- 1) Lista de Unidades do portal, com todos os períodos
INSERT INTO unidades.unidade (codigo, criado_por)
SELECT DISTINCT codigo, 'migracao' FROM comum.item_lista WHERE lista = 'UNIDADE_DEFENSORIA' ORDER BY codigo;

INSERT INTO unidades.periodo_unidade (unidade_id, inicio, fim, motivo, motivo_fim, nome, tipo, criado_em, criado_por)
SELECT u.id, i.inicio, i.fim, i.motivo, i.motivo_fim, i.descricao,
       CASE WHEN i.descricao LIKE 'Sede - %' THEN 'ADMINISTRACAO'
            WHEN i.descricao LIKE '%Núcleo%' THEN 'NUCLEO'
            WHEN i.descricao ~ ' - Fórum[^-]*$' THEN 'FORUM'
            ELSE 'UNIDADE' END,
       i.criado_em, i.criado_por
  FROM comum.item_lista i
  JOIN unidades.unidade u ON u.codigo = i.codigo
 WHERE i.lista = 'UNIDADE_DEFENSORIA';

DELETE FROM comum.item_lista WHERE lista = 'UNIDADE_DEFENSORIA';

-- Posto em fórum fica dentro da Unidade de mesmo nome ("Unidade Franca - Fórum" em "Unidade Franca"). Quando não há
-- uma Unidade só com o nome da cidade, ela não está em uso ou há outra candidata ("Osasco - Fórum Criminal" pode ficar em
-- "Osasco" ou em "Osasco - Criminal"), o posto fica sem superior, para a pessoa decidir.
UPDATE unidades.periodo_unidade p
   SET superior_id = s.unidade_id
  FROM unidades.periodo_unidade s
 WHERE p.tipo = 'FORUM' AND p.fim IS NULL AND s.fim IS NULL AND s.inicio <= current_date
   AND s.unidade_id <> p.unidade_id
   AND s.nome = regexp_replace(p.nome, ' - Fórum[^-]*$', '')
   AND NOT EXISTS (SELECT 1 FROM unidades.periodo_unidade o WHERE o.nome = replace(p.nome, ' - Fórum ', ' - ') AND o.id <> p.id);

-- As sedes trazem o endereço no nome
UPDATE unidades.periodo_unidade
   SET logradouro = regexp_replace(nome, '^Sede - (.*), (\d+)$', '\1'),
       numero = regexp_replace(nome, '^Sede - (.*), (\d+)$', '\2'),
       municipio = 'São Paulo'
 WHERE nome ~ '^Sede - Rua (Boa Vista|Líbero Badaró), \d+$';

-- 2) Regionais que estavam em Tabelas > Imóveis
ALTER TABLE imoveis.imovel DROP CONSTRAINT imovel_regional_id_fkey;

INSERT INTO unidades.unidade (codigo, regional, no_portal, criado_em, criado_por)
SELECT 'REGIONAL_' || id, TRUE, FALSE, criado_em, criado_por FROM imoveis.item_apoio WHERE tipo = 'REGIONAL' ORDER BY id;

INSERT INTO unidades.periodo_unidade (unidade_id, inicio, fim, motivo, motivo_fim, nome, criado_em, criado_por)
SELECT u.id, DATE '2000-01-01', CASE WHEN NOT a.ativo THEN current_date - 1 END, 'Vinda da tabela de regionais dos Imóveis.',
       CASE WHEN NOT a.ativo THEN 'Já estava desativada na tabela de regionais.' END, a.descricao, a.criado_em, a.criado_por
  FROM imoveis.item_apoio a
  JOIN unidades.unidade u ON u.codigo = 'REGIONAL_' || a.id
 WHERE a.tipo = 'REGIONAL';

UPDATE imoveis.imovel i SET regional_id = u.id
  FROM unidades.unidade u WHERE u.codigo = 'REGIONAL_' || i.regional_id;
ALTER TABLE imoveis.imovel ADD CONSTRAINT imovel_regional_id_fkey FOREIGN KEY (regional_id) REFERENCES unidades.unidade (id);
COMMENT ON COLUMN imoveis.imovel.regional_id IS 'Escolhida na tela; quando o imóvel tem Unidades de uma só Regional, vale a delas';

DELETE FROM imoveis.item_apoio WHERE tipo = 'REGIONAL';
ALTER TABLE imoveis.item_apoio DROP CONSTRAINT item_apoio_tipo_check;
ALTER TABLE imoveis.item_apoio ADD CONSTRAINT item_apoio_tipo_check
    CHECK (tipo IN ('CARACTERISTICA', 'CATEGORIA_GASTO', 'TIPO_DOCUMENTO', 'TIPO_SERVICO', 'TIPO_CONTRATO', 'TIPO_IMOVEL'));

-- Unidades que ficam em cada imóvel (uma Unidade pode ocupar mais de um)
CREATE TABLE imoveis.imovel_unidade (
    imovel_id   BIGINT NOT NULL REFERENCES imoveis.imovel (id) ON DELETE CASCADE,
    unidade_id  BIGINT NOT NULL REFERENCES unidades.unidade (id),
    PRIMARY KEY (imovel_id, unidade_id)
);
CREATE INDEX ix_imovel_unidade ON imoveis.imovel_unidade (unidade_id);

INSERT INTO imoveis.imovel_unidade (imovel_id, unidade_id)
SELECT i.id, p.unidade_id
  FROM imoveis.imovel i
  JOIN unidades.periodo_unidade p ON p.fim IS NULL AND p.tipo IS NOT NULL
   AND lower(p.nome) IN (lower(i.nome), 'unidade ' || lower(i.nome));

-- 3) Unidades da Frota: cada uma aponta para a Unidade do cadastro. A que não existir nele é criada.
ALTER TABLE frota.unidade ADD COLUMN unidade_defensoria_id BIGINT UNIQUE REFERENCES unidades.unidade (id);

DO $$
DECLARE
    f RECORD;
    destino BIGINT;
    da_regional BIGINT;
BEGIN
    -- as de nome igual escolhem primeiro; depois as que só não têm "Unidade" na frente
    FOR f IN SELECT * FROM frota.unidade x
              ORDER BY EXISTS (SELECT 1 FROM unidades.periodo_unidade p WHERE lower(p.nome) = lower(x.nome)) DESC, x.id LOOP
        SELECT p.unidade_id INTO destino
          FROM unidades.periodo_unidade p
          JOIN unidades.unidade u ON u.id = p.unidade_id AND NOT u.regional
         WHERE p.fim IS NULL AND lower(p.nome) IN (lower(f.nome), 'unidade ' || lower(f.nome))
           AND NOT EXISTS (SELECT 1 FROM frota.unidade o WHERE o.unidade_defensoria_id = p.unidade_id)
         ORDER BY lower(p.nome) = lower(f.nome) DESC LIMIT 1;
        IF destino IS NULL THEN
            INSERT INTO unidades.unidade (codigo, criado_em, criado_por) VALUES ('FROTA_' || f.id, f.criado_em, f.criado_por)
            RETURNING id INTO destino;
            INSERT INTO unidades.periodo_unidade (unidade_id, inicio, motivo, nome, tipo, criado_em, criado_por)
            VALUES (destino, DATE '2000-01-01', 'Vinda do cadastro de unidades da Frota.', f.nome, 'UNIDADE', f.criado_em, f.criado_por);
        END IF;
        UPDATE frota.unidade SET unidade_defensoria_id = destino WHERE id = f.id;

        da_regional := NULL;
        IF btrim(coalesce(f.regional, '')) <> '' THEN
            SELECT p.unidade_id INTO da_regional
              FROM unidades.periodo_unidade p JOIN unidades.unidade u ON u.id = p.unidade_id AND u.regional
             WHERE p.fim IS NULL
               AND regexp_replace(lower(p.nome), '^regional ', '') = regexp_replace(lower(btrim(f.regional)), '^regional ', '')
             ORDER BY p.id LIMIT 1;
            IF da_regional IS NULL THEN
                INSERT INTO unidades.unidade (codigo, regional, no_portal, criado_por)
                VALUES ('REGIONAL_FROTA_' || f.id, TRUE, FALSE, 'migracao') RETURNING id INTO da_regional;
                INSERT INTO unidades.periodo_unidade (unidade_id, inicio, motivo, nome, criado_por)
                VALUES (da_regional, DATE '2000-01-01', 'Vinda do cadastro de unidades da Frota.', btrim(f.regional), 'migracao');
            END IF;
        END IF;
        UPDATE unidades.periodo_unidade p
           SET sigla = f.sigla,
               regional_id = CASE WHEN p.superior_id IS NULL THEN da_regional END,
               logradouro = coalesce(p.logradouro, f.endereco)
         WHERE p.unidade_id = destino AND p.fim IS NULL;
        -- posto em fórum usa a Regional da Unidade em que fica
        UPDATE unidades.periodo_unidade s SET regional_id = da_regional
          FROM unidades.periodo_unidade p
         WHERE p.unidade_id = destino AND p.fim IS NULL AND s.unidade_id = p.superior_id AND s.fim IS NULL
           AND s.regional_id IS NULL AND s.superior_id IS NULL;
    END LOOP;
END $$;

ALTER TABLE frota.unidade ALTER COLUMN unidade_defensoria_id SET NOT NULL;
ALTER TABLE frota.unidade DROP COLUMN nome, DROP COLUMN sigla, DROP COLUMN regional, DROP COLUMN endereco;

-- 4) Gestores e fiscais de contrato: Unidade em que o servidor trabalha
ALTER TABLE contratos.responsavel ADD COLUMN unidade_id BIGINT REFERENCES unidades.unidade (id);
CREATE INDEX ix_responsavel_unidade ON contratos.responsavel (unidade_id);

-- ---------- Leitura pelos outros módulos ----------

-- Como a Unidade está hoje. A que ainda vai começar mostra o primeiro período; a encerrada, o último.
CREATE VIEW unidades.unidade_atual AS
SELECT u.id, u.codigo, u.regional AS eh_regional, p.id AS periodo_id, p.nome, p.sigla, p.regional_id, p.superior_id,
       nullif(concat_ws(' - ',
           nullif(concat_ws(', ', p.logradouro, p.numero, p.complemento), ''),
           p.bairro,
           p.municipio || '/' || p.uf,
           'CEP ' || p.cep), '') AS endereco
  FROM unidades.unidade u
  JOIN LATERAL (SELECT x.* FROM unidades.periodo_unidade x WHERE x.unidade_id = u.id
                 ORDER BY x.inicio <= current_date DESC,
                          CASE WHEN x.inicio <= current_date THEN x.inicio END DESC, x.inicio LIMIT 1) p ON TRUE;

-- Regional da Unidade hoje: a dela ou, se fica dentro de outra, a da Unidade superior
CREATE FUNCTION unidades.regional_de(unidade BIGINT) RETURNS BIGINT LANGUAGE sql STABLE AS $$
    WITH RECURSIVE subida (id, regional_id, superior_id, nivel) AS (
        SELECT a.id, a.regional_id, a.superior_id, 1 FROM unidades.unidade_atual a WHERE a.id = unidade
        UNION ALL
        SELECT a.id, a.regional_id, a.superior_id, s.nivel + 1
          FROM subida s JOIN unidades.unidade_atual a ON a.id = s.superior_id
         WHERE s.nivel < 20
    )
    SELECT regional_id FROM subida WHERE superior_id IS NULL LIMIT 1
$$;

-- ---------- Parâmetros em Tabelas ----------

INSERT INTO comum.item_lista (lista, codigo, descricao, inicio, motivo, criado_por) VALUES
    ('TIPO_UNIDADE', 'UNIDADE', 'Unidade', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TIPO_UNIDADE', 'FORUM', 'Posto em fórum', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TIPO_UNIDADE', 'ADMINISTRACAO', 'Sede administrativa', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TIPO_UNIDADE', 'NUCLEO', 'Núcleo', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao');

INSERT INTO comum.regra_vigencia (regra, valor, inicio, motivo, criado_por) VALUES
    ('UNIDADE_REGIONAL', 'NAO_EXIGE', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('UNIDADE_ENDERECO', 'NAO_EXIGE', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao');

INSERT INTO comum.perfil_acesso (perfil_id, area, nivel)
SELECT p.id, 'UNIDADES', n.nivel
  FROM comum.perfil p
  JOIN (VALUES ('MASTER', 'COMPLETO'), ('GESTOR', 'COMPLETO'), ('DIRETOR_CONTRATOS', 'CONSULTA'),
               ('OPERADOR', 'CONSULTA'), ('CONSULTA', 'CONSULTA'), ('AUDITORIA', 'CONSULTA')) AS n (codigo, nivel)
    ON n.codigo = p.codigo;

-- Atalho da tela inicial que apontava para a tela antiga
UPDATE comum.preferencia_tela_inicial
   SET atalhos = array_to_string(array_replace(string_to_array(atalhos, ','), 'tabelas.unidades-defensoria', 'unidades.lista'), ',')
 WHERE atalhos LIKE '%tabelas.unidades-defensoria%';
