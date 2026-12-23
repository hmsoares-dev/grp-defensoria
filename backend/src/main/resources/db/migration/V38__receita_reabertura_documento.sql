-- Correções do módulo Receita (revisão de 23/12/2026, aprovadas por Henrique).

-- Reabrir um mês exige motivo. Fica o da última reabertura; o histórico completo está na trilha de auditoria.
ALTER TABLE receita.mes_receita ADD COLUMN motivo_reabertura VARCHAR(500);

-- O mesmo número de documento pode se repetir em exercícios diferentes; no mesmo exercício e UG, continua proibido.
DROP INDEX receita.uk_arrecadacao_documento;
CREATE UNIQUE INDEX uk_arrecadacao_documento
    ON receita.arrecadacao (unidade_gestora_id, exercicio, tipo_documento, numero_documento)
    WHERE numero_documento IS NOT NULL AND situacao NOT IN ('ESTORNADA', 'EXCLUIDA');

-- Busca de receita que parece repetida (mesma UG, data e valor) antes de gravar
CREATE INDEX ix_arrecadacao_ug_data ON receita.arrecadacao (unidade_gestora_id, data_credito);
