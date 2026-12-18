-- Módulo Tabelas: cadastro de Unidades Gestoras pela tela.
-- Novos campos: sigla, CNPJ e em quais módulos a UG pode ser escolhida.
ALTER TABLE comum.unidade_gestora
    ADD COLUMN sigla          VARCHAR(20),
    ADD COLUMN cnpj           VARCHAR(14),
    ADD COLUMN usa_receita    BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN usa_orcamento  BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN usa_contratos  BOOLEAN NOT NULL DEFAULT TRUE;

UPDATE comum.unidade_gestora SET sigla = 'DPG'   WHERE codigo = '420101';
UPDATE comum.unidade_gestora SET sigla = 'FAJ'   WHERE codigo = '420030';
UPDATE comum.unidade_gestora SET sigla = 'EDEPE' WHERE codigo = '420031';
