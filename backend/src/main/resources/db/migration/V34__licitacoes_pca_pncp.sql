-- Módulos Plano de Contratações Anual (PCA) e Licitações (pedido de Henrique, 21/12/2026). O PCA é um módulo
-- separado porque várias áreas o alimentam; as tabelas dos dois ficam no mesmo schema.
-- Fecha a ponta anterior a Contratos e Atas: demandas das Unidades (DFD) → Plano de Contratações Anual (PCA,
-- art. 12, VII, da Lei 14.133/2021) → processo de contratação com ETP, Termo de Referência e pesquisa de preços
-- (arts. 18 e 23) → fases da licitação ou da contratação direta (art. 17 e art. 72) → resultado por item →
-- publicação e sincronização com o Portal Nacional de Contratações Públicas (PNCP, art. 174).
CREATE SCHEMA IF NOT EXISTS licitacoes;

-- ---------------------------------------------------------------------------------------------------------
-- Tabelas de domínio do PNCP (modalidades, amparos legais, categorias...). Códigos iguais aos do PNCP, para
-- montar os envios. A carga abaixo é a lista conhecida em 12/2026; a tela "PNCP" do módulo atualiza tudo
-- direto do portal (serviços /v1/modalidades, /v1/amparos-legais etc.).
-- ---------------------------------------------------------------------------------------------------------
CREATE TABLE licitacoes.dominio_pncp (
    tabela         VARCHAR(30)   NOT NULL CHECK (tabela IN ('MODALIDADE', 'INSTRUMENTO_CONVOCATORIO', 'MODO_DISPUTA',
                                                  'CRITERIO_JULGAMENTO', 'AMPARO_LEGAL', 'CATEGORIA_ITEM_PCA',
                                                  'CATALOGO', 'TIPO_DOCUMENTO', 'TIPO_BENEFICIO')),
    codigo         INTEGER       NOT NULL,
    nome           VARCHAR(500)  NOT NULL,
    ativo          BOOLEAN       NOT NULL DEFAULT TRUE,
    atualizado_em  TIMESTAMPTZ   NOT NULL DEFAULT now(),
    PRIMARY KEY (tabela, codigo)
);
COMMENT ON TABLE licitacoes.dominio_pncp IS 'Tabelas de domínio do PNCP (códigos do Manual de Integração); atualizadas pela tela PNCP';

INSERT INTO licitacoes.dominio_pncp (tabela, codigo, nome) VALUES
    ('MODALIDADE', 1, 'Leilão - Eletrônico'),
    ('MODALIDADE', 2, 'Diálogo Competitivo'),
    ('MODALIDADE', 3, 'Concurso'),
    ('MODALIDADE', 4, 'Concorrência - Eletrônica'),
    ('MODALIDADE', 5, 'Concorrência - Presencial'),
    ('MODALIDADE', 6, 'Pregão - Eletrônico'),
    ('MODALIDADE', 7, 'Pregão - Presencial'),
    ('MODALIDADE', 8, 'Dispensa'),
    ('MODALIDADE', 9, 'Inexigibilidade'),
    ('MODALIDADE', 10, 'Manifestação de Interesse'),
    ('MODALIDADE', 11, 'Pré-qualificação'),
    ('MODALIDADE', 12, 'Credenciamento'),
    ('MODALIDADE', 13, 'Leilão - Presencial'),
    ('INSTRUMENTO_CONVOCATORIO', 1, 'Edital'),
    ('INSTRUMENTO_CONVOCATORIO', 2, 'Aviso de Contratação Direta'),
    ('INSTRUMENTO_CONVOCATORIO', 3, 'Ato que autoriza a Contratação Direta'),
    ('MODO_DISPUTA', 1, 'Aberto'),
    ('MODO_DISPUTA', 2, 'Fechado'),
    ('MODO_DISPUTA', 3, 'Aberto-Fechado'),
    ('MODO_DISPUTA', 4, 'Dispensa Com Disputa'),
    ('MODO_DISPUTA', 5, 'Não se aplica'),
    ('MODO_DISPUTA', 6, 'Fechado-Aberto'),
    ('CRITERIO_JULGAMENTO', 1, 'Menor preço'),
    ('CRITERIO_JULGAMENTO', 2, 'Maior desconto'),
    ('CRITERIO_JULGAMENTO', 4, 'Técnica e preço'),
    ('CRITERIO_JULGAMENTO', 5, 'Maior lance'),
    ('CRITERIO_JULGAMENTO', 6, 'Maior retorno econômico'),
    ('CRITERIO_JULGAMENTO', 7, 'Não se aplica'),
    ('CRITERIO_JULGAMENTO', 8, 'Melhor técnica'),
    ('CRITERIO_JULGAMENTO', 9, 'Conteúdo artístico'),
    ('AMPARO_LEGAL', 1, 'Lei 14.133/2021, Art. 28, I (pregão)'),
    ('AMPARO_LEGAL', 2, 'Lei 14.133/2021, Art. 28, II (concorrência)'),
    ('AMPARO_LEGAL', 3, 'Lei 14.133/2021, Art. 28, III (concurso)'),
    ('AMPARO_LEGAL', 4, 'Lei 14.133/2021, Art. 28, IV (leilão)'),
    ('AMPARO_LEGAL', 5, 'Lei 14.133/2021, Art. 28, V (diálogo competitivo)'),
    ('AMPARO_LEGAL', 6, 'Lei 14.133/2021, Art. 74, I (fornecedor exclusivo)'),
    ('AMPARO_LEGAL', 7, 'Lei 14.133/2021, Art. 74, II (profissional do setor artístico)'),
    ('AMPARO_LEGAL', 8, 'Lei 14.133/2021, Art. 74, III, a (serviço técnico especializado - estudos e projetos)'),
    ('AMPARO_LEGAL', 9, 'Lei 14.133/2021, Art. 74, III, b (pareceres, perícias e avaliações)'),
    ('AMPARO_LEGAL', 10, 'Lei 14.133/2021, Art. 74, III, c (assessorias ou consultorias técnicas e auditorias)'),
    ('AMPARO_LEGAL', 11, 'Lei 14.133/2021, Art. 74, III, d (fiscalização, supervisão ou gerenciamento de obras)'),
    ('AMPARO_LEGAL', 12, 'Lei 14.133/2021, Art. 74, III, e (patrocínio ou defesa de causas judiciais ou administrativas)'),
    ('AMPARO_LEGAL', 13, 'Lei 14.133/2021, Art. 74, III, f (treinamento e aperfeiçoamento de pessoal)'),
    ('AMPARO_LEGAL', 14, 'Lei 14.133/2021, Art. 74, III, g (restauração de obras de arte e bens históricos)'),
    ('AMPARO_LEGAL', 15, 'Lei 14.133/2021, Art. 74, III, h (controles de qualidade e tecnológico)'),
    ('AMPARO_LEGAL', 16, 'Lei 14.133/2021, Art. 74, IV (credenciamento)'),
    ('AMPARO_LEGAL', 17, 'Lei 14.133/2021, Art. 74, V (aquisição ou locação de imóvel)'),
    ('AMPARO_LEGAL', 18, 'Lei 14.133/2021, Art. 75, I (obras e serviços de engenharia de pequeno valor)'),
    ('AMPARO_LEGAL', 19, 'Lei 14.133/2021, Art. 75, II (outros serviços e compras de pequeno valor)'),
    ('AMPARO_LEGAL', 20, 'Lei 14.133/2021, Art. 75, III, a (licitação deserta)'),
    ('AMPARO_LEGAL', 21, 'Lei 14.133/2021, Art. 75, III, b (licitação fracassada)'),
    ('AMPARO_LEGAL', 24, 'Lei 14.133/2021, Art. 75, IV, c (produtos para pesquisa e desenvolvimento)'),
    ('AMPARO_LEGAL', 38, 'Lei 14.133/2021, Art. 75, VIII (emergência ou calamidade pública)'),
    ('CATEGORIA_ITEM_PCA', 1, 'Material'),
    ('CATEGORIA_ITEM_PCA', 2, 'Serviço'),
    ('CATEGORIA_ITEM_PCA', 3, 'Obras'),
    ('CATEGORIA_ITEM_PCA', 4, 'Serviços de Engenharia'),
    ('CATEGORIA_ITEM_PCA', 5, 'Soluções de TIC'),
    ('CATEGORIA_ITEM_PCA', 6, 'Locação de Imóveis'),
    ('CATEGORIA_ITEM_PCA', 7, 'Alienação/Concessão/Permissão'),
    ('CATEGORIA_ITEM_PCA', 8, 'Obras e Serviços de Engenharia'),
    ('CATALOGO', 1, 'CNBS (CATMAT/CATSER)'),
    ('CATALOGO', 2, 'Outros'),
    ('TIPO_DOCUMENTO', 1, 'Aviso de Contratação Direta'),
    ('TIPO_DOCUMENTO', 2, 'Edital'),
    ('TIPO_DOCUMENTO', 3, 'Minuta do Contrato'),
    ('TIPO_DOCUMENTO', 4, 'Termo de Referência'),
    ('TIPO_DOCUMENTO', 5, 'Anteprojeto'),
    ('TIPO_DOCUMENTO', 6, 'Projeto Básico'),
    ('TIPO_DOCUMENTO', 7, 'Estudo Técnico Preliminar'),
    ('TIPO_DOCUMENTO', 8, 'Projeto Executivo'),
    ('TIPO_DOCUMENTO', 9, 'Mapa de Riscos'),
    ('TIPO_DOCUMENTO', 10, 'DFD'),
    ('TIPO_DOCUMENTO', 16, 'Outros'),
    ('TIPO_BENEFICIO', 1, 'Participação exclusiva para ME/EPP'),
    ('TIPO_BENEFICIO', 2, 'Subcontratação para ME/EPP'),
    ('TIPO_BENEFICIO', 3, 'Cota reservada para ME/EPP'),
    ('TIPO_BENEFICIO', 4, 'Sem benefício'),
    ('TIPO_BENEFICIO', 5, 'Não se aplica');

-- Como cada UG aparece no PNCP: CNPJ do órgão e código da unidade compradora cadastrada no portal.
CREATE TABLE licitacoes.unidade_pncp (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    unidade_gestora_id  BIGINT        NOT NULL UNIQUE REFERENCES comum.unidade_gestora (id),
    cnpj_orgao          VARCHAR(14)   NOT NULL,
    codigo_unidade      VARCHAR(20)   NOT NULL,
    criado_em           TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por          VARCHAR(100)  NOT NULL,
    alterado_em         TIMESTAMPTZ,
    alterado_por        VARCHAR(100),
    versao              BIGINT        NOT NULL DEFAULT 0
);
COMMENT ON TABLE licitacoes.unidade_pncp IS 'CNPJ do órgão e código da unidade compradora no PNCP, por Unidade Gestora';

-- ---------------------------------------------------------------------------------------------------------
-- Demandas das Unidades (Documento de Formalização da Demanda, DFD)
-- ---------------------------------------------------------------------------------------------------------
CREATE TABLE licitacoes.demanda (
    id                    BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    unidade_gestora_id    BIGINT         NOT NULL REFERENCES comum.unidade_gestora (id),
    ano                   SMALLINT       NOT NULL,
    numero                INTEGER        NOT NULL,
    unidade_requisitante  VARCHAR(255)   NOT NULL,
    responsavel           VARCHAR(200)   NOT NULL,
    objeto                VARCHAR(2000)  NOT NULL,
    justificativa         VARCHAR(4000)  NOT NULL,
    categoria_pca         INTEGER        NOT NULL,
    data_desejada         DATE           NOT NULL,
    prioridade            VARCHAR(10)    NOT NULL CHECK (prioridade IN ('ALTA', 'MEDIA', 'BAIXA')),
    contratacao_vigente   VARCHAR(300),
    situacao              VARCHAR(20)    NOT NULL CHECK (situacao IN ('RASCUNHO', 'ENVIADA', 'DEVOLVIDA',
                                                                       'INCLUIDA_PCA', 'REJEITADA')),
    enviada_em            TIMESTAMPTZ,
    analisada_em          TIMESTAMPTZ,
    analisada_por         VARCHAR(100),
    parecer_analise       VARCHAR(1000),
    criado_em             TIMESTAMPTZ    NOT NULL DEFAULT now(),
    criado_por            VARCHAR(100)   NOT NULL,
    alterado_em           TIMESTAMPTZ,
    alterado_por          VARCHAR(100),
    versao                BIGINT         NOT NULL DEFAULT 0,
    CONSTRAINT ux_demanda_numero UNIQUE (unidade_gestora_id, ano, numero)
);
COMMENT ON TABLE licitacoes.demanda IS 'Demanda de uma Unidade para o PCA do ano (DFD); ao ser incluída, seus itens viram itens do PCA';
COMMENT ON COLUMN licitacoes.demanda.ano IS 'Ano do PCA em que a contratação deve acontecer';
COMMENT ON COLUMN licitacoes.demanda.contratacao_vigente IS 'Contrato ou ata atual que esta demanda renova ou substitui, se houver';

CREATE TABLE licitacoes.demanda_item (
    id                    BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    demanda_id            BIGINT          NOT NULL REFERENCES licitacoes.demanda (id) ON DELETE CASCADE,
    numero                INTEGER         NOT NULL,
    tipo                  VARCHAR(10)     NOT NULL CHECK (tipo IN ('MATERIAL', 'SERVICO')),
    codigo_catalogo       VARCHAR(100),
    descricao             VARCHAR(2048)   NOT NULL,
    unidade_fornecimento  VARCHAR(255)    NOT NULL,
    quantidade            NUMERIC(17, 4)  NOT NULL CHECK (quantidade > 0),
    valor_unitario        NUMERIC(17, 4)  NOT NULL CHECK (valor_unitario >= 0),
    criado_em             TIMESTAMPTZ     NOT NULL DEFAULT now(),
    criado_por            VARCHAR(100)    NOT NULL,
    alterado_em           TIMESTAMPTZ,
    alterado_por          VARCHAR(100),
    versao                BIGINT          NOT NULL DEFAULT 0,
    CONSTRAINT ux_demanda_item UNIQUE (demanda_id, numero)
);

-- ---------------------------------------------------------------------------------------------------------
-- Plano de Contratações Anual (PCA) e seus itens (campos do PNCP, seção 9 do Manual de Integração)
-- ---------------------------------------------------------------------------------------------------------
CREATE TABLE licitacoes.pca (
    id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    unidade_gestora_id   BIGINT         NOT NULL REFERENCES comum.unidade_gestora (id),
    ano                  SMALLINT       NOT NULL,
    situacao             VARCHAR(20)    NOT NULL CHECK (situacao IN ('ELABORACAO', 'APROVADO', 'PUBLICADO')),
    data_aprovacao       DATE,
    ato_aprovacao        VARCHAR(300),
    aprovado_por         VARCHAR(100),
    observacao           VARCHAR(2000),
    pncp_sequencial      INTEGER,
    pncp_enviado_em      TIMESTAMPTZ,
    motivo_reabertura    VARCHAR(1000),
    reaberto_por         VARCHAR(100),
    reaberto_em          TIMESTAMPTZ,
    criado_em            TIMESTAMPTZ    NOT NULL DEFAULT now(),
    criado_por           VARCHAR(100)   NOT NULL,
    alterado_em          TIMESTAMPTZ,
    alterado_por         VARCHAR(100),
    versao               BIGINT         NOT NULL DEFAULT 0,
    CONSTRAINT ux_pca UNIQUE (unidade_gestora_id, ano)
);
COMMENT ON COLUMN licitacoes.pca.situacao IS 'ELABORACAO recebe itens; APROVADO e PUBLICADO (no PNCP) ficam fechados para inclusões';
COMMENT ON COLUMN licitacoes.pca.pncp_sequencial IS 'Sequencial que o PNCP deu ao plano no primeiro envio';

CREATE TABLE licitacoes.pca_item (
    id                             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    pca_id                         BIGINT          NOT NULL REFERENCES licitacoes.pca (id),
    numero_item                    INTEGER         NOT NULL,
    demanda_id                     BIGINT          REFERENCES licitacoes.demanda (id),
    categoria_pca                  INTEGER         NOT NULL,
    catalogo                       INTEGER         NOT NULL,
    tipo                           VARCHAR(10)     NOT NULL CHECK (tipo IN ('MATERIAL', 'SERVICO')),
    classificacao_superior_codigo  VARCHAR(100)    NOT NULL,
    classificacao_superior_nome    VARCHAR(255)    NOT NULL,
    pdm_codigo                     VARCHAR(100),
    pdm_descricao                  VARCHAR(255),
    codigo_item                    VARCHAR(100),
    descricao                      VARCHAR(2048)   NOT NULL,
    unidade_fornecimento           VARCHAR(255)    NOT NULL,
    quantidade                     NUMERIC(17, 4)  NOT NULL CHECK (quantidade >= 0),
    valor_unitario                 NUMERIC(17, 4)  NOT NULL CHECK (valor_unitario >= 0),
    valor_total                    NUMERIC(17, 4)  NOT NULL CHECK (valor_total >= 0),
    valor_orcamento_exercicio      NUMERIC(17, 4)  NOT NULL CHECK (valor_orcamento_exercicio >= 0),
    data_desejada                  DATE            NOT NULL,
    unidade_requisitante           VARCHAR(255),
    grupo_contratacao_codigo       VARCHAR(100),
    grupo_contratacao_nome         VARCHAR(255),
    excluido                       BOOLEAN         NOT NULL DEFAULT FALSE,
    justificativa_alteracao        VARCHAR(255),
    pncp_situacao                  VARCHAR(20)     NOT NULL DEFAULT 'NAO_ENVIADO'
                                   CHECK (pncp_situacao IN ('NAO_ENVIADO', 'ENVIADO', 'ALTERADO', 'EXCLUIDO')),
    criado_em                      TIMESTAMPTZ     NOT NULL DEFAULT now(),
    criado_por                     VARCHAR(100)    NOT NULL,
    alterado_em                    TIMESTAMPTZ,
    alterado_por                   VARCHAR(100),
    versao                         BIGINT          NOT NULL DEFAULT 0,
    CONSTRAINT ux_pca_item UNIQUE (pca_id, numero_item)
);
COMMENT ON COLUMN licitacoes.pca_item.excluido IS 'Item retirado do plano (fica guardado; no PNCP é excluído com justificativa)';
COMMENT ON COLUMN licitacoes.pca_item.pncp_situacao IS 'NAO_ENVIADO, ENVIADO, ALTERADO (precisa retificar no PNCP) ou EXCLUIDO (já excluído no PNCP)';
COMMENT ON COLUMN licitacoes.pca_item.justificativa_alteracao IS 'Motivo da última alteração ou exclusão depois de publicado (vai ao PNCP)';

-- ---------------------------------------------------------------------------------------------------------
-- Processo de contratação (licitação ou contratação direta)
-- ---------------------------------------------------------------------------------------------------------
CREATE TABLE licitacoes.processo (
    id                            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    unidade_gestora_id            BIGINT          NOT NULL REFERENCES comum.unidade_gestora (id),
    ano                           SMALLINT        NOT NULL,
    numero                        INTEGER         NOT NULL,
    processo_administrativo       VARCHAR(30)     NOT NULL,
    forma                         VARCHAR(20)     NOT NULL CHECK (forma IN ('LICITACAO', 'DISPENSA', 'INEXIGIBILIDADE')),
    objeto                        VARCHAR(5120)   NOT NULL,
    informacao_complementar       VARCHAR(5120),
    modalidade                    INTEGER         NOT NULL,
    instrumento_convocatorio      INTEGER         NOT NULL,
    modo_disputa                  INTEGER         NOT NULL,
    criterio_julgamento           INTEGER         NOT NULL,
    amparo_legal                  INTEGER         NOT NULL,
    srp                           BOOLEAN         NOT NULL DEFAULT FALSE,
    numero_compra                 VARCHAR(50),
    data_abertura_proposta        TIMESTAMP,
    data_encerramento_proposta    TIMESTAMP,
    link_sistema_origem           VARCHAR(512),
    justificativa_presencial      VARCHAR(512),
    agente_contratacao            VARCHAR(200),
    equipe_apoio                  VARCHAR(1000),
    justificativa_fora_pca        VARCHAR(2000),
    parecer_juridico_data         DATE,
    parecer_juridico_conclusao    VARCHAR(25)     CHECK (parecer_juridico_conclusao IN ('FAVORAVEL', 'FAVORAVEL_COM_RESSALVAS', 'DESFAVORAVEL')),
    parecer_juridico_observacao   VARCHAR(2000),
    disponibilidade_orcamentaria  VARCHAR(1000),
    autorizacao_data              DATE,
    autorizacao_autoridade        VARCHAR(200),
    fase                          VARCHAR(25)     NOT NULL,
    situacao                      VARCHAR(20)     NOT NULL CHECK (situacao IN ('EM_ANDAMENTO', 'SUSPENSA', 'HOMOLOGADA',
                                                                               'DESERTA', 'FRACASSADA', 'REVOGADA', 'ANULADA')),
    motivo_situacao               VARCHAR(1000),
    data_homologacao              DATE,
    pncp_ano                      SMALLINT,
    pncp_sequencial               INTEGER,
    pncp_enviado_em               TIMESTAMPTZ,
    pncp_pendente                 BOOLEAN         NOT NULL DEFAULT FALSE,
    criado_em                     TIMESTAMPTZ     NOT NULL DEFAULT now(),
    criado_por                    VARCHAR(100)    NOT NULL,
    alterado_em                   TIMESTAMPTZ,
    alterado_por                  VARCHAR(100),
    versao                        BIGINT          NOT NULL DEFAULT 0,
    CONSTRAINT ux_processo_numero UNIQUE (unidade_gestora_id, ano, numero)
);
CREATE INDEX ix_processo_administrativo ON licitacoes.processo (processo_administrativo);
COMMENT ON TABLE licitacoes.processo IS 'Processo de contratação: licitação (art. 17) ou contratação direta (art. 72), com fases e envio ao PNCP';
COMMENT ON COLUMN licitacoes.processo.numero_compra IS 'Número do edital ou aviso (sem o ano), como vai ao PNCP';
COMMENT ON COLUMN licitacoes.processo.pncp_pendente IS 'Alterado depois de publicado no PNCP: precisa retificar';

CREATE TABLE licitacoes.fase_processo (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    processo_id  BIGINT         NOT NULL REFERENCES licitacoes.processo (id) ON DELETE CASCADE,
    fase         VARCHAR(25)    NOT NULL,
    inicio       DATE           NOT NULL,
    fim          DATE,
    observacao   VARCHAR(2000),
    criado_em    TIMESTAMPTZ    NOT NULL DEFAULT now(),
    criado_por   VARCHAR(100)   NOT NULL,
    alterado_em  TIMESTAMPTZ,
    alterado_por VARCHAR(100),
    versao       BIGINT         NOT NULL DEFAULT 0
);
CREATE INDEX ix_fase_processo ON licitacoes.fase_processo (processo_id, inicio);

CREATE TABLE licitacoes.processo_item (
    id                         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    processo_id                BIGINT          NOT NULL REFERENCES licitacoes.processo (id) ON DELETE CASCADE,
    numero_item                INTEGER         NOT NULL,
    pca_item_id                BIGINT          REFERENCES licitacoes.pca_item (id),
    tipo                       VARCHAR(10)     NOT NULL CHECK (tipo IN ('MATERIAL', 'SERVICO')),
    codigo_catalogo            VARCHAR(20),
    descricao                  VARCHAR(2048)   NOT NULL,
    unidade_medida             VARCHAR(30)     NOT NULL,
    quantidade                 NUMERIC(17, 4)  NOT NULL CHECK (quantidade > 0),
    valor_unitario_estimado    NUMERIC(17, 4)  CHECK (valor_unitario_estimado >= 0),
    metodo_calculo             VARCHAR(10)     NOT NULL DEFAULT 'MEDIANA' CHECK (metodo_calculo IN ('MEDIA', 'MEDIANA', 'MENOR')),
    justificativa_pesquisa     VARCHAR(2000),
    criterio_julgamento        INTEGER         NOT NULL,
    tipo_beneficio             INTEGER         NOT NULL,
    orcamento_sigiloso         BOOLEAN         NOT NULL DEFAULT FALSE,
    situacao                   VARCHAR(20)     NOT NULL DEFAULT 'EM_ANDAMENTO'
                               CHECK (situacao IN ('EM_ANDAMENTO', 'HOMOLOGADO', 'CANCELADO', 'DESERTO', 'FRACASSADO')),
    fornecedor_id              BIGINT          REFERENCES contratos.fornecedor (id),
    porte_fornecedor           INTEGER,
    quantidade_homologada      NUMERIC(17, 4),
    valor_unitario_homologado  NUMERIC(17, 4),
    data_resultado             DATE,
    pncp_resultado_enviado     BOOLEAN         NOT NULL DEFAULT FALSE,
    criado_em                  TIMESTAMPTZ     NOT NULL DEFAULT now(),
    criado_por                 VARCHAR(100)    NOT NULL,
    alterado_em                TIMESTAMPTZ,
    alterado_por               VARCHAR(100),
    versao                     BIGINT          NOT NULL DEFAULT 0,
    CONSTRAINT ux_processo_item UNIQUE (processo_id, numero_item)
);
CREATE INDEX ix_processo_item_pca ON licitacoes.processo_item (pca_item_id);
COMMENT ON COLUMN licitacoes.processo_item.valor_unitario_estimado IS 'Preço de referência: calculado pela pesquisa de preços (média, mediana ou menor das cotações válidas)';
COMMENT ON COLUMN licitacoes.processo_item.justificativa_pesquisa IS 'Obrigatória com menos de 3 cotações válidas (IN SEGES 65/2021, art. 6º, §5º)';

-- Pesquisa de preços (art. 23 da Lei 14.133 e IN SEGES 65/2021, art. 5º): uma linha por preço coletado
CREATE TABLE licitacoes.cotacao (
    id                 BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    processo_item_id   BIGINT          NOT NULL REFERENCES licitacoes.processo_item (id) ON DELETE CASCADE,
    fonte              VARCHAR(25)     NOT NULL CHECK (fonte IN ('PAINEL_PRECOS', 'CONTRATACAO_SIMILAR',
                                                                 'MIDIA_ESPECIALIZADA', 'FORNECEDOR', 'NOTA_FISCAL')),
    origem             VARCHAR(300)    NOT NULL,
    documento          VARCHAR(14),
    data_cotacao       DATE            NOT NULL,
    valor_unitario     NUMERIC(17, 4)  NOT NULL CHECK (valor_unitario > 0),
    referencia         VARCHAR(512),
    descartada         BOOLEAN         NOT NULL DEFAULT FALSE,
    motivo_descarte    VARCHAR(500),
    criado_em          TIMESTAMPTZ     NOT NULL DEFAULT now(),
    criado_por         VARCHAR(100)    NOT NULL,
    alterado_em        TIMESTAMPTZ,
    alterado_por       VARCHAR(100),
    versao             BIGINT          NOT NULL DEFAULT 0
);
CREATE INDEX ix_cotacao_item ON licitacoes.cotacao (processo_item_id);

-- ETP e Termo de Referência: um de cada por processo, com o texto de cada seção exigida pela lei
CREATE TABLE licitacoes.documento_planejamento (
    id                      BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    processo_id             BIGINT          NOT NULL REFERENCES licitacoes.processo (id) ON DELETE CASCADE,
    tipo                    VARCHAR(5)      NOT NULL CHECK (tipo IN ('ETP', 'TR')),
    situacao                VARCHAR(15)     NOT NULL CHECK (situacao IN ('RASCUNHO', 'CONCLUIDO', 'DISPENSADO')),
    justificativa_dispensa  VARCHAR(2000),
    responsavel             VARCHAR(200),
    concluido_em            TIMESTAMPTZ,
    concluido_por           VARCHAR(100),
    criado_em               TIMESTAMPTZ     NOT NULL DEFAULT now(),
    criado_por              VARCHAR(100)    NOT NULL,
    alterado_em             TIMESTAMPTZ,
    alterado_por            VARCHAR(100),
    versao                  BIGINT          NOT NULL DEFAULT 0,
    CONSTRAINT ux_documento_planejamento UNIQUE (processo_id, tipo)
);

CREATE TABLE licitacoes.documento_secao (
    documento_id  BIGINT        NOT NULL REFERENCES licitacoes.documento_planejamento (id) ON DELETE CASCADE,
    secao         VARCHAR(40)   NOT NULL,
    texto         TEXT          NOT NULL,
    PRIMARY KEY (documento_id, secao)
);

-- Arquivos do processo (edital, aviso, ETP, TR assinados...) que vão ao PNCP
CREATE TABLE licitacoes.arquivo (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    processo_id         BIGINT          NOT NULL REFERENCES licitacoes.processo (id) ON DELETE CASCADE,
    tipo_documento      INTEGER         NOT NULL,
    titulo              VARCHAR(255)    NOT NULL,
    nome_arquivo        VARCHAR(255)    NOT NULL,
    tipo_conteudo       VARCHAR(100)    NOT NULL,
    tamanho             BIGINT          NOT NULL,
    conteudo            BYTEA           NOT NULL,
    pncp_sequencial     INTEGER,
    pncp_enviado_em     TIMESTAMPTZ,
    criado_em           TIMESTAMPTZ     NOT NULL DEFAULT now(),
    criado_por          VARCHAR(100)    NOT NULL,
    alterado_em         TIMESTAMPTZ,
    alterado_por        VARCHAR(100),
    versao              BIGINT          NOT NULL DEFAULT 0
);
CREATE INDEX ix_arquivo_processo ON licitacoes.arquivo (processo_id);

-- ---------------------------------------------------------------------------------------------------------
-- Registro de cada comunicação com o PNCP (o que foi enviado, para onde, e o que o portal respondeu)
-- ---------------------------------------------------------------------------------------------------------
CREATE TABLE licitacoes.envio_pncp (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    operacao      VARCHAR(120)   NOT NULL,
    pca_id        BIGINT         REFERENCES licitacoes.pca (id),
    processo_id   BIGINT         REFERENCES licitacoes.processo (id) ON DELETE SET NULL,
    ambiente      VARCHAR(15)    NOT NULL CHECK (ambiente IN ('TREINAMENTO', 'PRODUCAO')),
    metodo        VARCHAR(10)    NOT NULL,
    endereco      VARCHAR(500)   NOT NULL,
    conteudo      TEXT,
    status_http   INTEGER,
    resposta      TEXT,
    sucesso       BOOLEAN        NOT NULL,
    criado_em     TIMESTAMPTZ    NOT NULL DEFAULT now(),
    criado_por    VARCHAR(100)   NOT NULL,
    alterado_em   TIMESTAMPTZ,
    alterado_por  VARCHAR(100),
    versao        BIGINT         NOT NULL DEFAULT 0
);
CREATE INDEX ix_envio_pncp_data ON licitacoes.envio_pncp (criado_em DESC);

-- ---------------------------------------------------------------------------------------------------------
-- Perfis padrão: mesmo nível que já têm nos outros módulos
-- ---------------------------------------------------------------------------------------------------------
INSERT INTO comum.perfil_acesso (perfil_id, area, nivel)
SELECT p.id, n.area, n.nivel
  FROM comum.perfil p
  JOIN (VALUES ('CONSULTA', 'PCA', 'CONSULTA'),
               ('CONSULTA', 'LICITACOES', 'CONSULTA'),
               ('AUDITORIA', 'PCA', 'CONSULTA'),
               ('AUDITORIA', 'LICITACOES', 'CONSULTA'),
               ('GESTOR', 'PCA', 'COMPLETO'),
               ('GESTOR', 'PCA_DEMANDAS', 'COMPLETO'),
               ('GESTOR', 'PCA_APROVACAO', 'EDICAO'),
               ('GESTOR', 'LICITACOES', 'COMPLETO'),
               ('GESTOR', 'LICITACOES_PNCP', 'EDICAO'),
               ('OPERADOR', 'PCA', 'EDICAO'),
               ('OPERADOR', 'PCA_DEMANDAS', 'EDICAO'),
               ('OPERADOR', 'LICITACOES', 'EDICAO')) AS n (codigo, area, nivel)
    ON n.codigo = p.codigo;

-- Áreas que registram as demandas e alimentam o PCA; consultam o plano.
INSERT INTO comum.perfil (nome, descricao, codigo, acesso_total) VALUES
    ('Requisitante de demandas', 'Áreas e Unidades que registram e enviam as demandas (DFD) para o Plano de Contratações Anual; consultam o plano.',
     'REQUISITANTE', FALSE);
INSERT INTO comum.perfil_acesso (perfil_id, area, nivel)
SELECT p.id, n.area, n.nivel
  FROM comum.perfil p,
       (VALUES ('PCA', 'CONSULTA'), ('PCA_DEMANDAS', 'COMPLETO')) AS n (area, nivel)
 WHERE p.codigo = 'REQUISITANTE';

-- Master (pedido de Henrique): acesso completo a todos os módulos e tarefas, menos Tabelas. Entre as tarefas
-- está reabrir um PCA já publicado no PNCP, que fora o Administrador só o Master faz.
INSERT INTO comum.perfil (nome, descricao, codigo, acesso_total) VALUES
    ('Master', 'Acesso completo a todos os módulos e tarefas, menos Tabelas. Pode reabrir o PCA publicado no PNCP.',
     'MASTER', FALSE);
INSERT INTO comum.perfil_acesso (perfil_id, area, nivel)
SELECT p.id, a.area, 'COMPLETO'
  FROM comum.perfil p,
       (VALUES ('RECEITA'), ('RECEITA_FECHAMENTO'), ('RECEITA_EXCLUSAO'), ('ORCAMENTO'), ('ORCAMENTO_PUBLICACAO'),
               ('ORCAMENTO_IMPORTACAO'), ('PCA'), ('PCA_DEMANDAS'), ('PCA_APROVACAO'), ('PCA_REABERTURA'),
               ('LICITACOES'), ('LICITACOES_PNCP'), ('CONTRATOS'), ('CONTRATOS_DIRECAO'), ('ATAS'), ('DESPESAS'),
               ('OBRAS'), ('OBRAS_REABERTURA'), ('FROTA'), ('IMOVEIS'), ('PERFIS'), ('AUDITORIA')) AS a (area)
 WHERE p.codigo = 'MASTER';
