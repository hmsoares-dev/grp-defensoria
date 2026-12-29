-- Controle Interno: apontamentos do TCE-SP, pedidos extraordinários e prestação de contas anual.
-- O número V57 é da cópia de segurança diária.
CREATE SCHEMA IF NOT EXISTS controle_interno;

CREATE TABLE controle_interno.processo_tce (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    numero           VARCHAR(30)   NOT NULL UNIQUE,
    tipo             VARCHAR(30)   NOT NULL,
    exercicio        INTEGER,
    assunto          VARCHAR(500)  NOT NULL,
    relator          VARCHAR(150),
    fiscalizacao     VARCHAR(100),
    resultado        VARCHAR(30),
    data_decisao     DATE,
    link             VARCHAR(500),
    observacao       VARCHAR(2000),
    criado_em        TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por       VARCHAR(100)  NOT NULL,
    alterado_em      TIMESTAMPTZ,
    alterado_por     VARCHAR(100),
    versao           BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT ck_processo_tce_decisao CHECK (resultado IS NULL OR data_decisao IS NOT NULL)
);
COMMENT ON COLUMN controle_interno.processo_tce.tipo IS 'Lista TCE_TIPO_PROCESSO (comum.item_lista)';

CREATE TABLE controle_interno.registro (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    especie          VARCHAR(20)    NOT NULL CHECK (especie IN ('APONTAMENTO', 'PEDIDO')),
    processo_id      BIGINT         REFERENCES controle_interno.processo_tce (id),
    orgao            VARCHAR(30),
    titulo           VARCHAR(200)   NOT NULL,
    descricao        VARCHAR(10000) NOT NULL,
    tipo             VARCHAR(30)    NOT NULL,
    assunto          VARCHAR(30)    NOT NULL,
    documento        VARCHAR(30),
    numero_documento VARCHAR(100),
    data_documento   DATE           NOT NULL,
    data_ciencia     DATE,
    prazo            DATE,
    unidade_id       BIGINT         REFERENCES unidades.unidade (id),
    responsavel      VARCHAR(150),
    processo_interno VARCHAR(50),
    anterior_id      BIGINT         REFERENCES controle_interno.registro (id),
    situacao         VARCHAR(20)    NOT NULL
        CHECK (situacao IN ('A_PROVIDENCIAR', 'EM_ANDAMENTO', 'RESPONDIDO', 'ATENDIDO', 'ENCERRADO')),
    criado_em        TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por       VARCHAR(100)  NOT NULL,
    alterado_em      TIMESTAMPTZ,
    alterado_por     VARCHAR(100),
    versao           BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT ck_registro_especie CHECK (
        (especie = 'APONTAMENTO' AND processo_id IS NOT NULL AND documento IS NOT NULL AND orgao IS NULL)
        OR (especie = 'PEDIDO' AND orgao IS NOT NULL AND documento IS NULL AND anterior_id IS NULL)),
    CONSTRAINT ck_registro_anterior CHECK (anterior_id <> id)
);
CREATE INDEX ix_registro_processo ON controle_interno.registro (processo_id);
CREATE INDEX ix_registro_anterior ON controle_interno.registro (anterior_id);
CREATE INDEX ix_registro_unidade ON controle_interno.registro (unidade_id);
COMMENT ON TABLE controle_interno.registro IS 'Apontamento do TCE-SP ou pedido extraordinário';
COMMENT ON COLUMN controle_interno.registro.documento IS 'Documento em que o apontamento está (lista TCE_ORIGEM)';
COMMENT ON COLUMN controle_interno.registro.anterior_id IS 'Apontamento de outro ano que este repete';

CREATE TABLE controle_interno.providencia (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    registro_id      BIGINT        NOT NULL REFERENCES controle_interno.registro (id),
    descricao        VARCHAR(2000) NOT NULL,
    responsavel      VARCHAR(150),
    prazo            DATE,
    concluida_em     DATE,
    criado_em        TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por       VARCHAR(100)  NOT NULL,
    alterado_em      TIMESTAMPTZ,
    alterado_por     VARCHAR(100),
    versao           BIGINT        NOT NULL DEFAULT 0
);
CREATE INDEX ix_providencia_registro ON controle_interno.providencia (registro_id);

CREATE TABLE controle_interno.historico_registro (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    registro_id      BIGINT        NOT NULL REFERENCES controle_interno.registro (id),
    situacao         VARCHAR(20)   NOT NULL,
    data             DATE          NOT NULL,
    observacao       VARCHAR(2000),
    criado_em        TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por       VARCHAR(100)  NOT NULL,
    alterado_em      TIMESTAMPTZ,
    alterado_por     VARCHAR(100),
    versao           BIGINT        NOT NULL DEFAULT 0
);
CREATE INDEX ix_historico_registro ON controle_interno.historico_registro (registro_id);

CREATE TABLE controle_interno.prestacao (
    id                 BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    exercicio          INTEGER       NOT NULL,
    unidade_gestora_id BIGINT        NOT NULL REFERENCES comum.unidade_gestora (id),
    prazo              DATE          NOT NULL,
    processo_id        BIGINT        REFERENCES controle_interno.processo_tce (id),
    responsavel        VARCHAR(150),
    observacao         VARCHAR(2000),
    enviada_em         DATE,
    protocolo          VARCHAR(200),
    motivo_reabertura  VARCHAR(2000),
    criado_em        TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por       VARCHAR(100)  NOT NULL,
    alterado_em      TIMESTAMPTZ,
    alterado_por     VARCHAR(100),
    versao           BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT ux_prestacao UNIQUE (exercicio, unidade_gestora_id),
    CONSTRAINT ck_prestacao_envio CHECK ((enviada_em IS NULL) = (protocolo IS NULL))
);

CREATE TABLE controle_interno.item_prestacao (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    prestacao_id     BIGINT        NOT NULL REFERENCES controle_interno.prestacao (id),
    codigo           VARCHAR(30),
    nome             VARCHAR(300)  NOT NULL,
    situacao         VARCHAR(20)   NOT NULL
        CHECK (situacao IN ('PENDENTE', 'EM_ELABORACAO', 'PRONTO', 'NAO_SE_APLICA')),
    responsavel      VARCHAR(150),
    prazo            DATE,
    observacao       VARCHAR(1000),
    criado_em        TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por       VARCHAR(100)  NOT NULL,
    alterado_em      TIMESTAMPTZ,
    alterado_por     VARCHAR(100),
    versao           BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT ux_item_prestacao UNIQUE (prestacao_id, nome)
);
COMMENT ON COLUMN controle_interno.item_prestacao.codigo IS 'Código na lista TCE_DOCUMENTO_PRESTACAO; vazio se foi incluído só nesta prestação';

-- Cada arquivo é de um processo, de um apontamento ou pedido, ou de um documento da prestação, e sai junto com ele
CREATE TABLE controle_interno.arquivo (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    processo_id       BIGINT        REFERENCES controle_interno.processo_tce (id) ON DELETE CASCADE,
    registro_id       BIGINT        REFERENCES controle_interno.registro (id) ON DELETE CASCADE,
    item_prestacao_id BIGINT        REFERENCES controle_interno.item_prestacao (id) ON DELETE CASCADE,
    titulo            VARCHAR(255)  NOT NULL,
    nome_arquivo      VARCHAR(255)  NOT NULL,
    tipo_conteudo     VARCHAR(100)  NOT NULL,
    tamanho           BIGINT        NOT NULL,
    conteudo          BYTEA         NOT NULL,
    criado_em        TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por       VARCHAR(100)  NOT NULL,
    alterado_em      TIMESTAMPTZ,
    alterado_por     VARCHAR(100),
    versao           BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT ck_arquivo_dono CHECK (num_nonnulls(processo_id, registro_id, item_prestacao_id) = 1)
);
CREATE INDEX ix_arquivo_processo ON controle_interno.arquivo (processo_id);
CREATE INDEX ix_arquivo_registro ON controle_interno.arquivo (registro_id);
CREATE INDEX ix_arquivo_item ON controle_interno.arquivo (item_prestacao_id);

INSERT INTO comum.regra_vigencia (regra, valor, inicio, motivo, criado_por) VALUES
    ('TCE_PRAZO_RESPOSTA', '15', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('TCE_AVISO_PRAZO', '10', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('TCE_PROVIDENCIA', 'EXIGE', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('TCE_PRESTACAO_PRAZO', '31', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('TCE_PRESTACAO_AVISO', '60', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('TCE_PRESTACAO_COMPLETA', 'EXIGE', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('ARQUIVO_CONTROLE_INTERNO', '30', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao');

INSERT INTO comum.item_lista (lista, codigo, descricao, inicio, motivo, criado_por) VALUES
    ('TCE_TIPO_PROCESSO', 'CONTAS_ANUAIS', 'Contas anuais', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_TIPO_PROCESSO', 'ACOMPANHAMENTO', 'Acompanhamento das contas', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_TIPO_PROCESSO', 'CONTRATO', 'Contrato, aditivo ou execução contratual', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_TIPO_PROCESSO', 'ADMISSAO', 'Admissão de pessoal', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_TIPO_PROCESSO', 'APOSENTADORIA', 'Aposentadoria ou pensão', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_TIPO_PROCESSO', 'REPASSE', 'Repasse ou parceria', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_TIPO_PROCESSO', 'ADIANTAMENTO', 'Adiantamento', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_TIPO_PROCESSO', 'FISCALIZACAO_OPERACIONAL', 'Fiscalização operacional', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_TIPO_PROCESSO', 'REPRESENTACAO', 'Representação ou denúncia', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_TIPO_PROCESSO', 'RECURSO', 'Recurso', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_TIPO_PROCESSO', 'OUTRO', 'Outro', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_RESULTADO', 'REGULAR', 'Regular', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_RESULTADO', 'REGULAR_RECOMENDACAO', 'Regular com recomendação', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_RESULTADO', 'REGULAR_RESSALVA', 'Regular com ressalva', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_RESULTADO', 'REGULAR_RESSALVA_RECOMENDACAO', 'Regular com ressalva e recomendação', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_RESULTADO', 'IRREGULAR', 'Irregular', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_RESULTADO', 'CONHECIMENTO', 'Tomou conhecimento', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_RESULTADO', 'OUTRO', 'Outro', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_TIPO_APONTAMENTO', 'FALHA', 'Falha apontada pela fiscalização', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_TIPO_APONTAMENTO', 'RECOMENDACAO', 'Recomendação', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_TIPO_APONTAMENTO', 'RESSALVA', 'Ressalva', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_TIPO_APONTAMENTO', 'DETERMINACAO', 'Determinação', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_TIPO_APONTAMENTO', 'ALERTA', 'Alerta', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_ORIGEM', 'RELATORIO', 'Relatório da fiscalização', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_ORIGEM', 'DESPACHO', 'Despacho', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_ORIGEM', 'VOTO', 'Voto', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_ORIGEM', 'ACORDAO', 'Acórdão ou sentença', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_ORIGEM', 'PARECER', 'Parecer (Ministério Público de Contas, PFE ou área técnica)', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_ORIGEM', 'OUTRO', 'Outro documento', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_ASSUNTO', 'PESSOAL', 'Pessoal e folha de pagamento', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_ASSUNTO', 'CARGOS', 'Cargos em comissão e quadro de pessoal', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_ASSUNTO', 'LICITACOES', 'Licitações', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_ASSUNTO', 'CONTRATOS', 'Contratos', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_ASSUNTO', 'ORCAMENTO', 'Orçamento e finanças', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_ASSUNTO', 'CONTABILIDADE', 'Contabilidade', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_ASSUNTO', 'PATRIMONIO', 'Patrimônio', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_ASSUNTO', 'ALMOXARIFADO', 'Almoxarifado', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_ASSUNTO', 'ADIANTAMENTOS', 'Adiantamentos e diárias', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_ASSUNTO', 'OBRAS', 'Obras e imóveis', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_ASSUNTO', 'FROTA', 'Frota', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_ASSUNTO', 'CONVENIOS', 'Convênios e parcerias', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_ASSUNTO', 'TRANSPARENCIA', 'Transparência', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_ASSUNTO', 'CONTROLE_INTERNO', 'Controle Interno', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_ASSUNTO', 'TECNOLOGIA', 'Tecnologia da informação', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_ASSUNTO', 'ATENDIMENTO', 'Atendimento e expansão do serviço', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_ASSUNTO', 'OUTRO', 'Outro', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_TIPO_PEDIDO', 'DOCUMENTOS', 'Requisição de documentos', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_TIPO_PEDIDO', 'INFORMACOES', 'Pedido de informações', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_TIPO_PEDIDO', 'ESCLARECIMENTOS', 'Pedido de esclarecimentos', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_TIPO_PEDIDO', 'QUESTIONARIO', 'Questionário ou levantamento', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_TIPO_PEDIDO', 'VISITA', 'Visita ou inspeção', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_TIPO_PEDIDO', 'OUTRO', 'Outro', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_ORGAO', 'TCE_SP', 'TCE-SP: diretoria de fiscalização', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_ORGAO', 'TCE_SP_RELATOR', 'TCE-SP: relator ou presidência', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_ORGAO', 'MPC', 'Ministério Público de Contas', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_ORGAO', 'OUTRO', 'Outro órgão', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao'),
    ('TCE_DOCUMENTO_PRESTACAO', 'RELATORIO_ATIVIDADES', 'Relatório de atividades do exercício', DATE '2000-01-01', 'Lista inicial do GRP (SisCOE e Instruções TCE-SP 01/2024).', 'migracao'),
    ('TCE_DOCUMENTO_PRESTACAO', 'ORDENADORES', 'Relação dos ordenadores de despesa, com os períodos', DATE '2000-01-01', 'Lista inicial do GRP (SisCOE e Instruções TCE-SP 01/2024).', 'migracao'),
    ('TCE_DOCUMENTO_PRESTACAO', 'RESPONSAVEIS', 'Relação dos responsáveis por tesouraria, almoxarifado e patrimônio, com os períodos', DATE '2000-01-01', 'Lista inicial do GRP (SisCOE e Instruções TCE-SP 01/2024).', 'migracao'),
    ('TCE_DOCUMENTO_PRESTACAO', 'CONTROLE_INTERNO', 'Responsável pelo Controle Interno e relatórios do período', DATE '2000-01-01', 'Lista inicial do GRP (SisCOE e Instruções TCE-SP 01/2024).', 'migracao'),
    ('TCE_DOCUMENTO_PRESTACAO', 'ATUALIZACAO_CADASTRAL', 'Declaração de atualização cadastral dos responsáveis', DATE '2000-01-01', 'Lista inicial do GRP (SisCOE e Instruções TCE-SP 01/2024).', 'migracao'),
    ('TCE_DOCUMENTO_PRESTACAO', 'ALMOXARIFADO', 'Inventário e movimento do almoxarifado', DATE '2000-01-01', 'Lista inicial do GRP (SisCOE e Instruções TCE-SP 01/2024).', 'migracao'),
    ('TCE_DOCUMENTO_PRESTACAO', 'FUNDO_ESPECIAL', 'Dados do fundo especial de despesa', DATE '2000-01-01', 'Lista inicial do GRP (SisCOE e Instruções TCE-SP 01/2024).', 'migracao'),
    ('TCE_DOCUMENTO_PRESTACAO', 'BENS_FURTO_EXTRAVIO', 'Processos de furto, roubo, extravio ou incêndio de bens permanentes', DATE '2000-01-01', 'Lista inicial do GRP (SisCOE e Instruções TCE-SP 01/2024).', 'migracao'),
    ('TCE_DOCUMENTO_PRESTACAO', 'OBRAS_DE_ARTE', 'Relação de obras de arte e objetos históricos', DATE '2000-01-01', 'Lista inicial do GRP (SisCOE e Instruções TCE-SP 01/2024).', 'migracao'),
    ('TCE_DOCUMENTO_PRESTACAO', 'BALANCOS', 'Balanços e demonstrações contábeis (Lei 4.320/1964)', DATE '2000-01-01', 'Lista inicial do GRP (SisCOE e Instruções TCE-SP 01/2024).', 'migracao'),
    ('TCE_DOCUMENTO_PRESTACAO', 'CAIXA_BANCOS', 'Boletim de caixa e bancos de 31/12, com a conciliação bancária', DATE '2000-01-01', 'Lista inicial do GRP (SisCOE e Instruções TCE-SP 01/2024).', 'migracao'),
    ('TCE_DOCUMENTO_PRESTACAO', 'RESTOS_A_PAGAR', 'Relação dos restos a pagar', DATE '2000-01-01', 'Lista inicial do GRP (SisCOE e Instruções TCE-SP 01/2024).', 'migracao'),
    ('TCE_DOCUMENTO_PRESTACAO', 'BALANCETE_DEZEMBRO', 'Balancetes de dezembro', DATE '2000-01-01', 'Lista inicial do GRP (SisCOE e Instruções TCE-SP 01/2024).', 'migracao'),
    ('TCE_DOCUMENTO_PRESTACAO', 'REPASSES_EXECUTIVO', 'Repasses mensais recebidos do Executivo', DATE '2000-01-01', 'Lista inicial do GRP (SisCOE e Instruções TCE-SP 01/2024).', 'migracao'),
    ('TCE_DOCUMENTO_PRESTACAO', 'CERTIDAO_CRC', 'Certidão de regularidade do contador no CRC', DATE '2000-01-01', 'Lista inicial do GRP (SisCOE e Instruções TCE-SP 01/2024).', 'migracao'),
    ('TCE_DOCUMENTO_PRESTACAO', 'CONTRATOS_GESTAO', 'Contratos de gestão, rateio e programa', DATE '2000-01-01', 'Lista inicial do GRP (SisCOE e Instruções TCE-SP 01/2024).', 'migracao'),
    ('TCE_DOCUMENTO_PRESTACAO', 'SITUACAO_ENTREGA', 'Comprovante da situação de entrega no SisCOE', DATE '2000-01-01', 'Lista inicial do GRP (SisCOE e Instruções TCE-SP 01/2024).', 'migracao');

INSERT INTO comum.perfil_acesso (perfil_id, area, nivel)
SELECT p.id, 'CONTROLE_INTERNO', n.nivel
  FROM comum.perfil p
  JOIN (VALUES ('MASTER', 'COMPLETO'), ('AUDITORIA', 'COMPLETO'), ('GESTOR', 'CONSULTA'), ('CONSULTA', 'CONSULTA')) AS n (codigo, nivel)
    ON n.codigo = p.codigo;
