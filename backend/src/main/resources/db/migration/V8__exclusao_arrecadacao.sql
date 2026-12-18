-- Exclusão de lançamento pelo Administrador (exclusão lógica).
-- O registro some das telas e dos totais, mas continua na base com quem excluiu, quando e o motivo,
-- e com todos os dados originais, para consulta no histórico de exclusões.
ALTER TABLE receita.arrecadacao ADD COLUMN excluido_em     TIMESTAMPTZ;
ALTER TABLE receita.arrecadacao ADD COLUMN excluido_por    VARCHAR(100);
ALTER TABLE receita.arrecadacao ADD COLUMN motivo_exclusao VARCHAR(500);
ALTER TABLE receita.arrecadacao ADD COLUMN situacao_anterior_exclusao VARCHAR(15);

ALTER TABLE receita.arrecadacao ADD CONSTRAINT ck_arrecadacao_exclusao
    CHECK ((situacao = 'EXCLUIDA') = (excluido_em IS NOT NULL AND excluido_por IS NOT NULL AND motivo_exclusao IS NOT NULL));

-- Documento de lançamento excluído também pode ser lançado de novo
DROP INDEX receita.uk_arrecadacao_documento;
CREATE UNIQUE INDEX uk_arrecadacao_documento ON receita.arrecadacao (unidade_gestora_id, tipo_documento, numero_documento)
    WHERE numero_documento IS NOT NULL AND situacao NOT IN ('ESTORNADA', 'EXCLUIDA');

CREATE INDEX ix_arrecadacao_excluidas ON receita.arrecadacao (excluido_em DESC) WHERE situacao = 'EXCLUIDA';
