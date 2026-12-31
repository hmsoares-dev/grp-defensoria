-- Revisão técnica de 31/12/2026: "000.123" e "123" são a mesma nota. Antes, o portal e o ateste aceitavam as duas, e
-- cada ateste libera um pagamento. O número continua guardado e mostrado como foi digitado.
-- Hífen e barra ficam na comparação: "123-1" é a nota 123 da série 1, e não a nota 1231.

CREATE FUNCTION comum.chave_documento(numero VARCHAR) RETURNS VARCHAR
    LANGUAGE sql IMMUTABLE PARALLEL SAFE
    AS $$ SELECT ltrim(regexp_replace(upper(numero), '[^A-Z0-9/-]', '', 'g'), '0') $$;

COMMENT ON FUNCTION comum.chave_documento IS 'Número de nota ou fatura sem pontos, espaços e zeros à esquerda, para achar repetidos';

DROP INDEX portal.ux_envio_nota;
CREATE UNIQUE INDEX ux_envio_nota ON portal.envio (fornecedor_id, comum.chave_documento(numero_nota), data_emissao)
    WHERE numero_nota IS NOT NULL AND situacao <> 'DEVOLVIDA';

ALTER TABLE contratos.ateste DROP CONSTRAINT uq_ateste_documento, DROP CONSTRAINT uq_ateste_documento_despesa;
CREATE UNIQUE INDEX uq_ateste_documento ON contratos.ateste (contrato_id, tipo_documento, comum.chave_documento(numero_documento));
CREATE UNIQUE INDEX uq_ateste_documento_despesa ON contratos.ateste (despesa_id, tipo_documento, comum.chave_documento(numero_documento));
