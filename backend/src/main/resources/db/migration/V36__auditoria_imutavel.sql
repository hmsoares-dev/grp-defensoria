-- A trilha de auditoria é só de inclusão, agora garantido pelo próprio banco: qualquer UPDATE, DELETE ou
-- TRUNCATE em comum.evento_auditoria é recusado, venha do GRP ou de um acesso direto ao banco.
CREATE FUNCTION comum.recusar_mudanca_auditoria() RETURNS trigger
    LANGUAGE plpgsql AS
$$
BEGIN
    RAISE EXCEPTION 'A trilha de auditoria não pode ser alterada nem apagada (% em %.%)',
        TG_OP, TG_TABLE_SCHEMA, TG_TABLE_NAME
        USING ERRCODE = 'insufficient_privilege';
END;
$$;

CREATE TRIGGER tg_evento_auditoria_imutavel
    BEFORE UPDATE OR DELETE ON comum.evento_auditoria
    FOR EACH ROW EXECUTE FUNCTION comum.recusar_mudanca_auditoria();

CREATE TRIGGER tg_evento_auditoria_sem_truncate
    BEFORE TRUNCATE ON comum.evento_auditoria
    FOR EACH STATEMENT EXECUTE FUNCTION comum.recusar_mudanca_auditoria();

COMMENT ON FUNCTION comum.recusar_mudanca_auditoria() IS 'Impede alterar ou apagar eventos da trilha de auditoria';
