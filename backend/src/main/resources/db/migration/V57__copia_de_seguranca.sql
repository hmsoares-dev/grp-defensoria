-- Cópia de segurança diária: o que foi feito (ou falhou) e as regras em Tabelas.
-- O registro só entra quando a cópia termina: se o GRP cair no meio, não sobra cópia "em andamento".
CREATE TABLE comum.copia_seguranca (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    iniciada_em     TIMESTAMPTZ  NOT NULL,
    terminada_em    TIMESTAMPTZ  NOT NULL,
    automatica      BOOLEAN      NOT NULL,
    solicitada_por  VARCHAR(100) NOT NULL,
    arquivo         VARCHAR(500),
    tamanho         BIGINT,
    sha256          CHAR(64),
    -- preenchido quando a cópia falhou
    erro            VARCHAR(1000),
    segundo_arquivo VARCHAR(500),
    -- a cópia principal deu certo, mas a da segunda pasta não
    erro_segunda    VARCHAR(1000),
    apagada_em      TIMESTAMPTZ,
    CONSTRAINT ck_copia_seguranca_resultado CHECK ((erro IS NULL) = (arquivo IS NOT NULL AND tamanho IS NOT NULL AND sha256 IS NOT NULL))
);
CREATE INDEX ix_copia_seguranca_inicio ON comum.copia_seguranca (iniciada_em DESC);

-- O caminho de uma pasta não cabe em 60 letras
ALTER TABLE comum.regra_vigencia ALTER COLUMN valor TYPE VARCHAR(250);

INSERT INTO comum.regra_vigencia (regra, valor, inicio, motivo, criado_por) VALUES
    ('COPIA_AUTOMATICA', 'PERMITE', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('COPIA_HORARIO', '18', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('COPIA_PASTA', 'PADRAO', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('COPIA_SEGUNDA_PASTA', 'NENHUMA', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('COPIA_GUARDA_DIAS', '30', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('COPIA_GUARDA_MESES', '12', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('COPIA_AVISO_DIAS', '2', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao');
