-- Etapa 3 das regras em Tabelas: exigências da fase preparatória, seções do ETP, troca de fonte, tamanho dos
-- arquivos e listas (TCE-SP e tipos de documento de pagamento) com início e fim. Os valores iniciais são os que
-- estavam no código: nada muda no dia da entrega.

INSERT INTO comum.regra_vigencia (regra, valor, inicio, motivo, criado_por) VALUES
    ('LICITACAO_EXIGE_ETP_LICITACAO', 'OBRIGATORIO', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('LICITACAO_EXIGE_TR_LICITACAO', 'OBRIGATORIO', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('LICITACAO_EXIGE_PARECER_LICITACAO', 'OBRIGATORIO', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('LICITACAO_EXIGE_DOTACAO_LICITACAO', 'OBRIGATORIO', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('LICITACAO_EXIGE_AUTORIZACAO_LICITACAO', 'OBRIGATORIO', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('LICITACAO_EXIGE_ETP_DISPENSA', 'OBRIGATORIO', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('LICITACAO_EXIGE_TR_DISPENSA', 'OBRIGATORIO', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('LICITACAO_EXIGE_PARECER_DISPENSA', 'OBRIGATORIO', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('LICITACAO_EXIGE_DOTACAO_DISPENSA', 'OBRIGATORIO', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('LICITACAO_EXIGE_AUTORIZACAO_DISPENSA', 'OBRIGATORIO', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('LICITACAO_EXIGE_ETP_INEXIGIBILIDADE', 'OBRIGATORIO', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('LICITACAO_EXIGE_TR_INEXIGIBILIDADE', 'OBRIGATORIO', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('LICITACAO_EXIGE_PARECER_INEXIGIBILIDADE', 'OBRIGATORIO', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('LICITACAO_EXIGE_DOTACAO_INEXIGIBILIDADE', 'OBRIGATORIO', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('LICITACAO_EXIGE_AUTORIZACAO_INEXIGIBILIDADE', 'OBRIGATORIO', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('LICITACAO_SECAO_ETP_PREVISAO_PCA', 'OPCIONAL', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('LICITACAO_SECAO_ETP_REQUISITOS', 'OPCIONAL', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('LICITACAO_SECAO_ETP_MERCADO', 'OPCIONAL', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('LICITACAO_SECAO_ETP_SOLUCAO', 'OPCIONAL', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('LICITACAO_SECAO_ETP_RESULTADOS', 'OPCIONAL', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('LICITACAO_SECAO_ETP_PROVIDENCIAS', 'OPCIONAL', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('LICITACAO_SECAO_ETP_CORRELATAS', 'OPCIONAL', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('LICITACAO_SECAO_ETP_IMPACTOS', 'OPCIONAL', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('ARQUIVO_LICITACOES', '30', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('ARQUIVO_CONTRATOS', '20', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('ARQUIVO_ATAS', '20', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('ARQUIVO_DESPESAS', '20', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('ORCAMENTO_TROCA_DE_FONTE', 'ACEITA', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('ARQUIVO_ORCAMENTO', '60', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao');

-- ---------- Listas do sistema ----------
-- Cada linha é um período de um item. Mudar o nome encerra a linha e abre outra: o histórico fica.
CREATE TABLE comum.item_lista (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    lista         VARCHAR(40)  NOT NULL,
    codigo        VARCHAR(30)  NOT NULL,
    descricao     VARCHAR(300) NOT NULL,
    inicio        DATE         NOT NULL,
    fim           DATE,
    motivo        VARCHAR(500) NOT NULL,
    motivo_fim    VARCHAR(500),
    criado_em     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    criado_por    VARCHAR(100) NOT NULL,
    alterado_em   TIMESTAMPTZ,
    alterado_por  VARCHAR(100),
    versao        BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT ck_item_lista_periodo CHECK (fim IS NULL OR fim >= inicio),
    CONSTRAINT uq_item_lista_inicio UNIQUE (lista, codigo, inicio)
);
CREATE UNIQUE INDEX uq_item_lista_aberto ON comum.item_lista (lista, codigo) WHERE fim IS NULL;
COMMENT ON COLUMN comum.item_lista.motivo_fim IS 'Só quando o item deixou de ser usado; vazio quando mudou de nome';

-- Domínios do Audesp: planilha "Novo Modelo da Fase IV", versão 2026_v05 (TCE-SP, 26/11/2026)
INSERT INTO comum.item_lista (lista, codigo, descricao, inicio, motivo, criado_por)
SELECT v.lista, v.codigo, v.descricao, DATE '2000-01-01', 'Lista do TCE-SP, modelo da Fase IV, versão 2026_v05.', 'migracao'
  FROM (VALUES
    ('AUDESP_CATEGORIA', '7', 'Obras'),
    ('AUDESP_CATEGORIA', '9', 'Serviços de Engenharia'),
    ('AUDESP_TIPO_OBJETO', '18', 'Implantação de aterro sanitário'),
    ('AUDESP_TIPO_OBJETO', '19', 'Outras obras e serviços de engenharia'),
    ('AUDESP_TIPO_CONTRATO', '1', 'Contrato (termo inicial)'),
    ('AUDESP_TIPO_CONTRATO', '2', 'Comodato'),
    ('AUDESP_TIPO_CONTRATO', '3', 'Arrendamento'),
    ('AUDESP_TIPO_CONTRATO', '4', 'Concessão'),
    ('AUDESP_TIPO_CONTRATO', '5', 'Termo de Adesão'),
    ('AUDESP_TIPO_CONTRATO', '7', 'Empenho (nota de empenho com força de contrato)'),
    ('AUDESP_TIPO_CONTRATO', '8', 'Outros'),
    ('AUDESP_TIPO_CONTRATO', '12', 'Carta Contrato'),
    ('AUDESP_REGIME_EXECUCAO', '1', 'Empreitada por preço unitário'),
    ('AUDESP_REGIME_EXECUCAO', '2', 'Empreitada por preço global'),
    ('AUDESP_REGIME_EXECUCAO', '3', 'Empreitada integral'),
    ('AUDESP_REGIME_EXECUCAO', '4', 'Contratação por tarefa'),
    ('AUDESP_REGIME_EXECUCAO', '5', 'Contratação integrada'),
    ('AUDESP_REGIME_EXECUCAO', '6', 'Contratação semi-integrada'),
    ('AUDESP_REGIME_EXECUCAO', '7', 'Execução direta'),
    ('AUDESP_REGIME_EXECUCAO', '8', 'Fornecimento e prestação de serviço associado'),
    ('AUDESP_REGIME_EXECUCAO', '9', 'Concessão pública com obra de engenharia'),
    ('AUDESP_REGIME_EXECUCAO', '10', 'Não se aplica'),
    ('AUDESP_AREA_ATUACAO', '1', 'Assistência social'),
    ('AUDESP_AREA_ATUACAO', '2', 'Educação e cultura'),
    ('AUDESP_AREA_ATUACAO', '3', 'Energia'),
    ('AUDESP_AREA_ATUACAO', '4', 'Energia elétrica'),
    ('AUDESP_AREA_ATUACAO', '5', 'Esporte'),
    ('AUDESP_AREA_ATUACAO', '6', 'Habitação'),
    ('AUDESP_AREA_ATUACAO', '7', 'Infraestrutura de saneamento'),
    ('AUDESP_AREA_ATUACAO', '8', 'Infraestrutura viária'),
    ('AUDESP_AREA_ATUACAO', '9', 'Meio ambiente'),
    ('AUDESP_AREA_ATUACAO', '10', 'Portos e aeroportos'),
    ('AUDESP_AREA_ATUACAO', '11', 'Saúde'),
    ('AUDESP_AREA_ATUACAO', '12', 'Segurança'),
    ('AUDESP_AREA_ATUACAO', '13', 'Transporte público'),
    ('AUDESP_AREA_ATUACAO', '14', 'Turismo'),
    ('AUDESP_TIPO_OBRA_SERVICO', '101', 'Obras: barragens'),
    ('AUDESP_TIPO_OBRA_SERVICO', '102', 'Obras: edificações - escolas e creches'),
    ('AUDESP_TIPO_OBRA_SERVICO', '103', 'Obras: edificações - hospitais e unidades básicas de saúde'),
    ('AUDESP_TIPO_OBRA_SERVICO', '104', 'Obras: edificações - residências'),
    ('AUDESP_TIPO_OBRA_SERVICO', '105', 'Obras: edificações - outras'),
    ('AUDESP_TIPO_OBRA_SERVICO', '106', 'Obras: iluminação pública'),
    ('AUDESP_TIPO_OBRA_SERVICO', '107', 'Obras: mobilidade urbana'),
    ('AUDESP_TIPO_OBRA_SERVICO', '108', 'Obras: pavimentação'),
    ('AUDESP_TIPO_OBRA_SERVICO', '109', 'Obras: pontes e viadutos'),
    ('AUDESP_TIPO_OBRA_SERVICO', '110', 'Obras: praças, parques e campos'),
    ('AUDESP_TIPO_OBRA_SERVICO', '111', 'Obras: saneamento - água'),
    ('AUDESP_TIPO_OBRA_SERVICO', '112', 'Obras: saneamento - drenagem'),
    ('AUDESP_TIPO_OBRA_SERVICO', '113', 'Obras: saneamento - esgoto'),
    ('AUDESP_TIPO_OBRA_SERVICO', '114', 'Obras: saneamento - resíduos sólidos'),
    ('AUDESP_TIPO_OBRA_SERVICO', '115', 'Obras: terminal rodoviário'),
    ('AUDESP_TIPO_OBRA_SERVICO', '116', 'Obras: trilhos e veículos sobre trilhos'),
    ('AUDESP_TIPO_OBRA_SERVICO', '199', 'Obras: outras'),
    ('AUDESP_TIPO_OBRA_SERVICO', '201', 'Serviços de engenharia: consultoria'),
    ('AUDESP_TIPO_OBRA_SERVICO', '202', 'Serviços de engenharia: elaboração de projetos'),
    ('AUDESP_TIPO_OBRA_SERVICO', '203', 'Serviços de engenharia: elevadores e escadas rolantes'),
    ('AUDESP_TIPO_OBRA_SERVICO', '204', 'Serviços de engenharia: fiscalização'),
    ('AUDESP_TIPO_OBRA_SERVICO', '205', 'Serviços de engenharia: gerenciamento e supervisão'),
    ('AUDESP_TIPO_OBRA_SERVICO', '206', 'Serviços de engenharia: instalações elétricas, de iluminação, hidrossanitárias, de águas pluviais, de sonorização, de comunicação e dados'),
    ('AUDESP_TIPO_OBRA_SERVICO', '207', 'Serviços de engenharia: limpeza urbana'),
    ('AUDESP_TIPO_OBRA_SERVICO', '208', 'Serviços de engenharia: paisagismo'),
    ('AUDESP_TIPO_OBRA_SERVICO', '209', 'Serviços de engenharia: recapeamento e tapa-buracos'),
    ('AUDESP_TIPO_OBRA_SERVICO', '210', 'Serviços de engenharia: sinalização horizontal e vertical de vias públicas ou rodovias'),
    ('AUDESP_TIPO_OBRA_SERVICO', '211', 'Serviços de engenharia: sistemas de alarmes em edificações'),
    ('AUDESP_TIPO_OBRA_SERVICO', '212', 'Serviços de engenharia: sistemas de climatização e ar condicionado'),
    ('AUDESP_TIPO_OBRA_SERVICO', '213', 'Serviços de engenharia: sistemas de combate a incêndio'),
    ('AUDESP_TIPO_OBRA_SERVICO', '214', 'Serviços de engenharia: sistemas de controle de acesso ou circuito fechado de televisão'),
    ('AUDESP_TIPO_OBRA_SERVICO', '215', 'Serviços de engenharia: sistemas de proteção contra descargas atmosféricas'),
    ('AUDESP_TIPO_OBRA_SERVICO', '216', 'Serviços de engenharia: sistemas de supervisão e automação predial'),
    ('AUDESP_TIPO_OBRA_SERVICO', '217', 'Serviços de engenharia: sistemas de telefonia e comunicação de dados'),
    ('AUDESP_TIPO_OBRA_SERVICO', '218', 'Serviços de engenharia: sistemas de ventilação e exaustão'),
    ('AUDESP_TIPO_OBRA_SERVICO', '299', 'Serviços de engenharia: outros'),
    ('AUDESP_SITUACAO_OBRA', '10', 'Em execução'),
    ('AUDESP_SITUACAO_OBRA', '20', 'Em execução - atrasada'),
    ('AUDESP_SITUACAO_OBRA', '30', 'Paralisada - atrasos no repasse - Governo Estadual'),
    ('AUDESP_SITUACAO_OBRA', '31', 'Paralisada - atrasos no repasse - Governo Federal'),
    ('AUDESP_SITUACAO_OBRA', '32', 'Paralisada - bloqueios no repasse - Governo Estadual'),
    ('AUDESP_SITUACAO_OBRA', '33', 'Paralisada - bloqueios no repasse - Governo Federal'),
    ('AUDESP_SITUACAO_OBRA', '34', 'Paralisada - suspensão no repasse - Governo Estadual'),
    ('AUDESP_SITUACAO_OBRA', '35', 'Paralisada - suspensão no repasse - Governo Federal'),
    ('AUDESP_SITUACAO_OBRA', '36', 'Paralisada - ação judicial'),
    ('AUDESP_SITUACAO_OBRA', '37', 'Paralisada - caso fortuito ou força maior'),
    ('AUDESP_SITUACAO_OBRA', '38', 'Paralisada - contingenciamento de recursos próprios'),
    ('AUDESP_SITUACAO_OBRA', '39', 'Paralisada - deficiências/insuficiências do projeto básico'),
    ('AUDESP_SITUACAO_OBRA', '40', 'Paralisada - inadimplemento/descumprimento de obrigações pela contratada'),
    ('AUDESP_SITUACAO_OBRA', '41', 'Paralisada - irregularidades nos preços e serviços contratados'),
    ('AUDESP_SITUACAO_OBRA', '42', 'Paralisada - pendências com desapropriações'),
    ('AUDESP_SITUACAO_OBRA', '43', 'Paralisada - pendências ou falta de licenciamento ambiental ou outras licenças'),
    ('AUDESP_SITUACAO_OBRA', '49', 'Paralisada - outros motivos'),
    ('AUDESP_SITUACAO_OBRA', '90', 'Encerrada - cumprimento integral'),
    ('AUDESP_SITUACAO_OBRA', '91', 'Encerrada - rescisão com imposição de sanção'),
    ('AUDESP_SITUACAO_OBRA', '92', 'Encerrada - rescisão sem imposição de sanção'),
    ('AUDESP_SITUACAO_OBRA', '93', 'Encerrada - anulada'),
    ('AUDESP_FONTE_RECURSO', '1', 'Tesouro'),
    ('AUDESP_FONTE_RECURSO', '2', 'Transferências e convênios estaduais - vinculados'),
    ('AUDESP_FONTE_RECURSO', '3', 'Recursos próprios de fundos especiais de despesa - vinculados'),
    ('AUDESP_FONTE_RECURSO', '4', 'Recursos próprios da administração indireta'),
    ('AUDESP_FONTE_RECURSO', '5', 'Transferências e convênios federais - vinculados'),
    ('AUDESP_FONTE_RECURSO', '6', 'Outras fontes de recursos'),
    ('AUDESP_FONTE_RECURSO', '7', 'Operações de crédito'),
    ('AUDESP_FONTE_RECURSO', '8', 'Emendas parlamentares individuais'),
    ('AUDESP_FONTE_RECURSO', '91', 'Tesouro - exercícios anteriores'),
    ('AUDESP_FONTE_RECURSO', '92', 'Transferências e convênios estaduais - exercícios anteriores'),
    ('AUDESP_FONTE_RECURSO', '93', 'Fundos especiais de despesa - exercícios anteriores'),
    ('AUDESP_FONTE_RECURSO', '94', 'Administração indireta - exercícios anteriores'),
    ('AUDESP_FONTE_RECURSO', '95', 'Transferências e convênios federais - exercícios anteriores'),
    ('AUDESP_FONTE_RECURSO', '96', 'Outras fontes - exercícios anteriores'),
    ('AUDESP_FONTE_RECURSO', '97', 'Operações de crédito - exercícios anteriores'),
    ('AUDESP_FONTE_RECURSO', '98', 'Emendas parlamentares - exercícios anteriores')
  ) AS v (lista, codigo, descricao);

INSERT INTO comum.item_lista (lista, codigo, descricao, inicio, motivo, criado_por) VALUES
    ('DOCUMENTO_PAGAMENTO', 'NOTA_FISCAL', 'Nota fiscal', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('DOCUMENTO_PAGAMENTO', 'FATURA', 'Fatura', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('DOCUMENTO_PAGAMENTO', 'OUTROS', 'Outros', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao');

-- Os tipos que alguém incluiu na tabela antiga (que o pagamento não usava) vêm junto; os inativos vêm encerrados
INSERT INTO comum.item_lista (lista, codigo, descricao, inicio, fim, motivo, motivo_fim, criado_por)
SELECT 'DOCUMENTO_PAGAMENTO', 'TIPO_' || i.id, i.descricao, DATE '2000-01-01',
       CASE WHEN i.ativo THEN NULL ELSE CURRENT_DATE - 1 END, 'Trazido da tabela Tipos de documento de pagamento.',
       CASE WHEN i.ativo THEN NULL ELSE 'Estava inativo.' END, i.criado_por
  FROM tabelas.item_tabela i
 WHERE i.tipo = 'TIPO_DOCUMENTO_PAGAMENTO' AND lower(i.descricao) NOT IN ('nota fiscal', 'fatura', 'outros');
DELETE FROM tabelas.item_tabela WHERE tipo = 'TIPO_DOCUMENTO_PAGAMENTO';

-- Quem confere a lista agora é a aplicação, pela data
ALTER TABLE contratos.pagamento DROP CONSTRAINT pagamento_tipo_documento_check;
ALTER TABLE contratos.pagamento ALTER COLUMN tipo_documento TYPE VARCHAR(30);
ALTER TABLE contratos.ateste DROP CONSTRAINT ateste_tipo_documento_check;
ALTER TABLE contratos.ateste ALTER COLUMN tipo_documento TYPE VARCHAR(30);
ALTER TABLE obras.obra DROP CONSTRAINT obra_categoria_check;
ALTER TABLE obras.obra DROP CONSTRAINT obra_tipo_objeto_check;
ALTER TABLE obras.obra DROP CONSTRAINT obra_tipo_contrato_check;
ALTER TABLE obras.obra DROP CONSTRAINT obra_area_atuacao_check;
ALTER TABLE obras.obra DROP CONSTRAINT obra_regime_execucao_check;
ALTER TABLE obras.situacao DROP CONSTRAINT situacao_codigo_check;
ALTER TABLE obras.situacao ADD CONSTRAINT ck_situacao_codigo CHECK (codigo BETWEEN 10 AND 49 OR codigo BETWEEN 90 AND 99);

-- O nome da situação fica no próprio registro: mudar a lista não altera o que já foi informado
ALTER TABLE obras.situacao ADD COLUMN descricao VARCHAR(300);
UPDATE obras.situacao s SET descricao = i.descricao
  FROM comum.item_lista i WHERE i.lista = 'AUDESP_SITUACAO_OBRA' AND i.codigo = s.codigo::text;
ALTER TABLE obras.situacao ALTER COLUMN descricao SET NOT NULL;
