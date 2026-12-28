-- Portal do fornecedor: a empresa entra com e-mail e senha próprios (não é usuário do AD), envia a nota fiscal e as
-- certidões em PDF e acompanha o envio. A consulta de pagamentos existe, mas começa desligada (regra PORTAL_CONSULTA_PAGAMENTOS).
CREATE SCHEMA IF NOT EXISTS portal;

-- Pessoa autorizada a usar o portal em nome de um fornecedor
CREATE TABLE portal.acesso_fornecedor (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    fornecedor_id  BIGINT       NOT NULL REFERENCES contratos.fornecedor (id),
    nome           VARCHAR(150) NOT NULL,
    email          VARCHAR(90)  NOT NULL,
    ativo          BOOLEAN      NOT NULL DEFAULT TRUE,
    convidado_em   TIMESTAMPTZ,
    criado_em      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    criado_por     VARCHAR(100) NOT NULL,
    alterado_em    TIMESTAMPTZ,
    alterado_por   VARCHAR(100),
    versao         BIGINT       NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX ux_acesso_fornecedor_email ON portal.acesso_fornecedor (lower(email));
CREATE INDEX ix_acesso_fornecedor ON portal.acesso_fornecedor (fornecedor_id);

-- Separada do cadastro, e fora do JPA, para que nada daqui apareça na trilha de auditoria. Só guarda resumos (hash).
CREATE TABLE portal.credencial (
    acesso_id          BIGINT PRIMARY KEY REFERENCES portal.acesso_fornecedor (id) ON DELETE CASCADE,
    senha_hash         VARCHAR(100),
    convite_hash       CHAR(64) UNIQUE,
    convite_expira_em  TIMESTAMPTZ,
    tentativas         INTEGER     NOT NULL DEFAULT 0,
    bloqueado_ate      TIMESTAMPTZ,
    ultimo_acesso_em   TIMESTAMPTZ
);
CREATE TABLE portal.sessao (
    token_hash   CHAR(64)    PRIMARY KEY,
    acesso_id    BIGINT      NOT NULL REFERENCES portal.acesso_fornecedor (id) ON DELETE CASCADE,
    criada_em    TIMESTAMPTZ NOT NULL DEFAULT now(),
    expira_em    TIMESTAMPTZ NOT NULL
);
CREATE INDEX ix_sessao_acesso ON portal.sessao (acesso_id);

-- Cada envio é de um contrato e de um mês: ou uma nota fiscal, ou um dos demais documentos
CREATE TABLE portal.envio (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    fornecedor_id    BIGINT        NOT NULL REFERENCES contratos.fornecedor (id),
    acesso_id        BIGINT        NOT NULL REFERENCES portal.acesso_fornecedor (id),
    contrato_id      BIGINT        NOT NULL REFERENCES contratos.contrato (id),
    mes_referencia   DATE          NOT NULL CHECK (EXTRACT(DAY FROM mes_referencia) = 1),
    documento_codigo VARCHAR(30),
    documento_nome   VARCHAR(300),
    numero_nota      VARCHAR(30),
    data_emissao     DATE,
    valor_total      NUMERIC(15,2) CHECK (valor_total > 0),
    situacao         VARCHAR(10)   NOT NULL CHECK (situacao IN ('ENVIADA', 'CONFERIDA', 'DEVOLVIDA')),
    analisado_em     TIMESTAMPTZ,
    analisado_por    VARCHAR(100),
    motivo_devolucao VARCHAR(1000),
    criado_em        TIMESTAMPTZ   NOT NULL DEFAULT now(),
    criado_por       VARCHAR(100)  NOT NULL,
    alterado_em      TIMESTAMPTZ,
    alterado_por     VARCHAR(100),
    versao           BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT ck_envio_devolucao CHECK ((situacao = 'DEVOLVIDA') = (motivo_devolucao IS NOT NULL)),
    CONSTRAINT ck_envio_nota_ou_documento CHECK (
        (documento_codigo IS NULL AND documento_nome IS NULL
            AND num_nulls(numero_nota, data_emissao, valor_total) = 0)
        OR (documento_codigo IS NOT NULL AND documento_nome IS NOT NULL
            AND num_nonnulls(numero_nota, data_emissao, valor_total) = 0))
);
CREATE INDEX ix_envio_fornecedor ON portal.envio (fornecedor_id);
CREATE INDEX ix_envio_contrato ON portal.envio (contrato_id, mes_referencia);
-- A mesma nota só entra de novo depois de devolvida
CREATE UNIQUE INDEX ux_envio_nota ON portal.envio (fornecedor_id, ltrim(upper(numero_nota), '0'), data_emissao)
    WHERE numero_nota IS NOT NULL AND situacao <> 'DEVOLVIDA';
COMMENT ON COLUMN portal.envio.documento_codigo IS 'Tipo do documento (lista DOCUMENTO_PORTAL); vazio na nota fiscal';

-- Unidades a que a nota se refere: uma ou mais. O valor total da nota não é dividido entre elas.
CREATE TABLE portal.envio_unidade (
    envio_id  BIGINT       NOT NULL REFERENCES portal.envio (id),
    codigo    VARCHAR(30)  NOT NULL,
    nome      VARCHAR(300) NOT NULL,
    PRIMARY KEY (envio_id, codigo)
);
COMMENT ON COLUMN portal.envio_unidade.nome IS 'Nome da Unidade no dia do envio (lista UNIDADE_DEFENSORIA)';

CREATE TABLE portal.arquivo_envio (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    envio_id         BIGINT       NOT NULL UNIQUE REFERENCES portal.envio (id),
    nome_arquivo     VARCHAR(255) NOT NULL,
    tamanho          BIGINT       NOT NULL,
    conteudo         BYTEA        NOT NULL,
    criado_em        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    criado_por       VARCHAR(100) NOT NULL,
    alterado_em      TIMESTAMPTZ,
    alterado_por     VARCHAR(100),
    versao           BIGINT       NOT NULL DEFAULT 0
);

-- Que documentos cada contrato pede, por mês de referência. Contrato sem nada definido aceita qualquer tipo da lista.
CREATE TABLE portal.documento_contrato (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    contrato_id      BIGINT       NOT NULL REFERENCES contratos.contrato (id),
    documento_codigo VARCHAR(30)  NOT NULL,
    inicio           DATE         NOT NULL CHECK (EXTRACT(DAY FROM inicio) = 1),
    fim              DATE         CHECK (EXTRACT(DAY FROM fim) = 1),
    criado_em        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    criado_por       VARCHAR(100) NOT NULL,
    alterado_em      TIMESTAMPTZ,
    alterado_por     VARCHAR(100),
    versao           BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT ck_documento_contrato_periodo CHECK (fim >= inicio)
);
CREATE INDEX ix_documento_contrato ON portal.documento_contrato (contrato_id);
CREATE UNIQUE INDEX ux_documento_contrato_aberto ON portal.documento_contrato (contrato_id, documento_codigo) WHERE fim IS NULL;
COMMENT ON COLUMN portal.documento_contrato.inicio IS 'Primeiro mês de referência em que o documento é pedido (dia 1)';
COMMENT ON COLUMN portal.documento_contrato.fim IS 'Último mês de referência em que o documento é pedido (dia 1); vazio = sem fim';

INSERT INTO comum.regra_vigencia (regra, valor, inicio, motivo, criado_por) VALUES
    ('PORTAL_CONSULTA_PAGAMENTOS', 'NAO_PERMITE', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('PORTAL_DOCUMENTOS', 'TODAS', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('PORTAL_PDF_COM_TEXTO', 'EXIGE', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('ARQUIVO_PORTAL', '5', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('PORTAL_VALIDADE_CONVITE', '7', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('PORTAL_SENHA_MINIMA', '10', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('PORTAL_TENTATIVAS_LOGIN', '5', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('PORTAL_BLOQUEIO_LOGIN', '15', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('PORTAL_TEMPO_SEM_USO', '30', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao');

-- Certidões de regularidade fiscal, social e trabalhista (Lei 14.133/2021, art. 68)
INSERT INTO comum.item_lista (lista, codigo, descricao, inicio, motivo, criado_por) VALUES
    ('DOCUMENTO_PORTAL', 'FEDERAL', 'Tributos federais e dívida ativa da União (inclui INSS)', DATE '2000-01-01', 'Lista inicial do GRP (Lei 14.133/2021, art. 68).', 'migracao'),
    ('DOCUMENTO_PORTAL', 'ESTADUAL', 'Tributos estaduais', DATE '2000-01-01', 'Lista inicial do GRP (Lei 14.133/2021, art. 68).', 'migracao'),
    ('DOCUMENTO_PORTAL', 'MUNICIPAL', 'Tributos municipais', DATE '2000-01-01', 'Lista inicial do GRP (Lei 14.133/2021, art. 68).', 'migracao'),
    ('DOCUMENTO_PORTAL', 'FGTS', 'Regularidade do FGTS (CRF)', DATE '2000-01-01', 'Lista inicial do GRP (Lei 14.133/2021, art. 68).', 'migracao'),
    ('DOCUMENTO_PORTAL', 'TRABALHISTA', 'Débitos trabalhistas (CNDT)', DATE '2000-01-01', 'Lista inicial do GRP (Lei 14.133/2021, art. 68).', 'migracao'),
    ('DOCUMENTO_PORTAL', 'OUTRO', 'Outro documento', DATE '2000-01-01', 'Lista inicial do GRP.', 'migracao');

-- Unidades: nomes tirados dos centros de custo do sistema de despesa atual (Unidades, postos em fóruns e sedes)
INSERT INTO comum.item_lista (lista, codigo, descricao, inicio, motivo, criado_por)
SELECT 'UNIDADE_DEFENSORIA', u.codigo, u.nome, DATE '2000-01-01',
       'Lista inicial do GRP, tirada dos centros de custo do sistema de despesa.', 'migracao'
  FROM (VALUES
    ('AMERICANA_FORUM', 'Unidade Americana - Fórum'),
    ('ARACATUBA', 'Unidade Araçatuba'),
    ('ARACATUBA_CRIMINAL', 'Unidade Araçatuba - Criminal'),
    ('ARACATUBA_FORUM_CRIMINAL', 'Unidade Araçatuba - Fórum Criminal'),
    ('ARARAQUARA', 'Unidade Araraquara'),
    ('ARARAQUARA_FORUM', 'Unidade Araraquara - Fórum'),
    ('ATIBAIA', 'Unidade Atibaia'),
    ('AVARE', 'Unidade Avaré'),
    ('AVARE_FORUM', 'Unidade Avaré - Fórum'),
    ('BARRETOS', 'Unidade Barretos'),
    ('BARRETOS_FORUM', 'Unidade Barretos - Fórum'),
    ('BAURU', 'Unidade Bauru'),
    ('BAURU_FORUM_CRIMINAL', 'Unidade Bauru - Fórum Criminal'),
    ('BAURU_FORUM_FAMILIA', 'Unidade Bauru - Fórum Família'),
    ('BRAGANCA_PAULISTA', 'Unidade Bragança Paulista'),
    ('BUTANTA', 'Unidade Butantã'),
    ('CAMPINAS', 'Unidade Campinas'),
    ('CAMPINAS_VILA_MIMOSA', 'Unidade Campinas - Vila Mimosa'),
    ('CAMPINAS_VILA_MIMOSA_FORUM', 'Unidade Campinas - Vila Mimosa - Fórum'),
    ('CARAGUATATUBA', 'Unidade Caraguatatuba'),
    ('CARAGUATATUBA_FORUM', 'Unidade Caraguatatuba - Fórum'),
    ('CARAPICUIBA', 'Unidade Carapicuíba'),
    ('CARAPICUIBA_FORUM', 'Unidade Carapicuíba - Fórum'),
    ('CENTRAL_CIVEL', 'Unidade Central Cível'),
    ('CIVEL', 'Unidade Cível'),
    ('CIVEL_CENTRAL', 'Unidade Cível Central'),
    ('CRIMINAL', 'Unidade Criminal'),
    ('DIADEMA', 'Unidade Diadema'),
    ('DIADEMA_FORUM', 'Unidade Diadema - Fórum'),
    ('DIPO', 'Unidade DIPO'),
    ('EXECUCAO_CRIMINAL', 'Unidade Execução Criminal'),
    ('FAMILIA', 'Unidade Família'),
    ('FAZENDA_PUBLICA', 'Unidade Fazenda Pública'),
    ('FERRAZ_DE_VASCONCELOS', 'Unidade Ferraz de Vasconcelos'),
    ('FRANCA', 'Unidade Franca'),
    ('FRANCA_FORUM', 'Unidade Franca - Fórum'),
    ('FRANCO_DA_ROCHA', 'Unidade Franco da Rocha'),
    ('FRANCO_DA_ROCHA_FORUM', 'Unidade Franco da Rocha - Fórum'),
    ('GUARUJA', 'Unidade Guarujá'),
    ('GUARUJA_FORUM', 'Unidade Guarujá - Fórum'),
    ('GUARUJA_FORUM_CIVEL_CRIMIN', 'Unidade Guarujá - Fórum Cível/Criminal'),
    ('GUARULHOS', 'Unidade Guarulhos'),
    ('GUARULHOS_CRIMINAL', 'Unidade Guarulhos - Criminal'),
    ('GUARULHOS_FORUM_CRIMINAL', 'Unidade Guarulhos - Fórum Criminal'),
    ('GUARULHOS_FORUM_FAMILIA', 'Unidade Guarulhos - Fórum Família'),
    ('GUARULHOS_FORUM_INFANCIA', 'Unidade Guarulhos - Fórum Infância'),
    ('INFANCIA_E_JUVENTUDE', 'Unidade Infância e Juventude'),
    ('IPIRANGA', 'Unidade Ipiranga'),
    ('ITANHAEM_FORUM', 'Unidade Itanhaém - Fórum'),
    ('ITAPETININGA', 'Unidade Itapetininga'),
    ('ITAPETININGA_FORUM', 'Unidade Itapetininga - Fórum'),
    ('ITAQUAQUECETUBA', 'Unidade Itaquaquecetuba'),
    ('ITAQUAQUECETUBA_FORUM', 'Unidade Itaquaquecetuba - Fórum'),
    ('ITAQUERA', 'Unidade Itaquera'),
    ('ITAQUERA_FORUM', 'Unidade Itaquera - Fórum'),
    ('JABAQUARA', 'Unidade Jabaquara'),
    ('JABAQUARA_FORUM', 'Unidade Jabaquara - Fórum'),
    ('JACAREI', 'Unidade Jacareí'),
    ('JACAREI_FORUM', 'Unidade Jacareí - Fórum'),
    ('JAU', 'Unidade Jaú'),
    ('JAU_FORUM', 'Unidade Jaú - Fórum'),
    ('JUNDIAI', 'Unidade Jundiaí'),
    ('JUNDIAI_FORUM', 'Unidade Jundiaí - Fórum'),
    ('JURI', 'Unidade Júri'),
    ('LAPA', 'Unidade Lapa'),
    ('LAPA_FORUM', 'Unidade Lapa - Fórum'),
    ('LIMEIRA', 'Unidade Limeira'),
    ('LIMEIRA_FORUM', 'Unidade Limeira - Fórum'),
    ('MARILIA', 'Unidade Marília'),
    ('MARILIA_FORUM', 'Unidade Marília - Fórum'),
    ('MAUA', 'Unidade Mauá'),
    ('MAUA_FORUM', 'Unidade Mauá - Fórum'),
    ('MOGI_DAS_CRUZES', 'Unidade Mogi das Cruzes'),
    ('MOGI_DAS_CRUZES_FORUM_CENT', 'Unidade Mogi das Cruzes - Fórum Central'),
    ('MOGI_DAS_CRUZES_FORUM_DIST', 'Unidade Mogi das Cruzes - Fórum Distrital'),
    ('NOSSA_SENHORA_DO_O', 'Unidade Nossa Senhora do Ó'),
    ('OSASCO', 'Unidade Osasco'),
    ('OSASCO_CRIMINAL', 'Unidade Osasco - Criminal'),
    ('OSASCO_FORUM_CRIMINAL', 'Unidade Osasco - Fórum Criminal'),
    ('OSASCO_FORUM_FAMILIA', 'Unidade Osasco - Fórum Família'),
    ('PENHA', 'Unidade Penha'),
    ('PENHA_FORUM', 'Unidade Penha - Fórum'),
    ('PINHEIROS', 'Unidade Pinheiros'),
    ('PIRACICABA', 'Unidade Piracicaba'),
    ('PIRACICABA_FORUM', 'Unidade Piracicaba - Fórum'),
    ('PRAIA_GRANDE', 'Unidade Praia Grande'),
    ('PRAIA_GRANDE_FORUM', 'Unidade Praia Grande - Fórum'),
    ('PRESIDENTE_PRUDENTE', 'Unidade Presidente Prudente'),
    ('PRESIDENTE_PRUDENTE_FORUM', 'Unidade Presidente Prudente - Fórum'),
    ('REGISTRO', 'Unidade Registro'),
    ('REGISTRO_FORUM', 'Unidade Registro - Fórum'),
    ('RIBEIRAO_PRETO', 'Unidade Ribeirão Preto'),
    ('RIBEIRAO_PRETO_FORUM', 'Unidade Ribeirão Preto - Fórum'),
    ('RIO_CLARO', 'Unidade Rio Claro'),
    ('RIO_CLARO_FORUM', 'Unidade Rio Claro - Fórum'),
    ('SANTANA', 'Unidade Santana'),
    ('SANTANA_FORUM', 'Unidade Santana - Fórum'),
    ('SANTO_AMARO', 'Unidade Santo Amaro'),
    ('SANTO_AMARO_FORUM', 'Unidade Santo Amaro - Fórum'),
    ('SANTO_AMARO_FORUM_II', 'Unidade Santo Amaro - Fórum II'),
    ('SANTO_ANDRE', 'Unidade Santo André'),
    ('SANTO_ANDRE_FORUM', 'Unidade Santo André - Fórum'),
    ('SANTOS', 'Unidade Santos'),
    ('SANTOS_FORUM_CENTRAL', 'Unidade Santos - Fórum Central'),
    ('SANTOS_FORUM_CIVEL', 'Unidade Santos - Fórum Cível'),
    ('SAO_BERNARDO_DO_CAMPO', 'Unidade São Bernardo do Campo'),
    ('SAO_BERNARDO_DO_CAMPO_FORU', 'Unidade São Bernardo do Campo - Fórum'),
    ('SAO_CARLOS', 'Unidade São Carlos'),
    ('SAO_CARLOS_FORUM_CIVEL', 'Unidade São Carlos - Fórum Cível'),
    ('SAO_CARLOS_FORUM_CRIMINAL', 'Unidade São Carlos - Fórum Criminal'),
    ('SAO_JOSE_DO_RIO_PRETO', 'Unidade São José do Rio Preto'),
    ('SAO_JOSE_DO_RIO_PRETO_FORU', 'Unidade São José do Rio Preto - Fórum Cível'),
    ('SAO_JOSE_DO_RIO_PRETO_FORU_2', 'Unidade São José do Rio Preto - Fórum Criminal'),
    ('SAO_JOSE_DOS_CAMPOS', 'Unidade São José dos Campos'),
    ('SAO_JOSE_DOS_CAMPOS_FORUM_', 'Unidade São José dos Campos - Fórum Criminal'),
    ('SAO_MIGUEL_PAULISTA', 'Unidade São Miguel Paulista'),
    ('SAO_MIGUEL_PAULISTA_FORUM', 'Unidade São Miguel Paulista - Fórum'),
    ('SAO_SEBASTIAO', 'Unidade São Sebastião'),
    ('SAO_VICENTE', 'Unidade São Vicente'),
    ('SAO_VICENTE_FORUM_CIVEL', 'Unidade São Vicente - Fórum Cível'),
    ('SAO_VICENTE_FORUM_FAMILIA', 'Unidade São Vicente - Fórum Família'),
    ('SOROCABA', 'Unidade Sorocaba'),
    ('SOROCABA_FORUM', 'Unidade Sorocaba - Fórum'),
    ('TATUAPE', 'Unidade Tatuapé'),
    ('TATUAPE_FORUM', 'Unidade Tatuapé - Fórum'),
    ('TAUBATE', 'Unidade Taubaté'),
    ('TAUBATE_FORUM_CIVEL', 'Unidade Taubaté - Fórum Cível'),
    ('TAUBATE_FORUM_CRIMINAL', 'Unidade Taubaté - Fórum Criminal'),
    ('TAUBATE_FORUM_CRIMINAL_II', 'Unidade Taubaté - Fórum Criminal II'),
    ('TRIBUNAL_MILITAR_FORUM', 'Unidade Tribunal Militar - Fórum'),
    ('TUPA', 'Unidade Tupã'),
    ('TUPA_FORUM', 'Unidade Tupã - Fórum'),
    ('VARAS_SINGULARES', 'Unidade Varas Singulares'),
    ('VILA_PRUDENTE', 'Unidade Vila Prudente'),
    ('VILA_PRUDENTE_FORUM', 'Unidade Vila Prudente - Fórum'),
    ('SEDE_RUA_BOA_VISTA_103', 'Sede - Rua Boa Vista, 103'),
    ('SEDE_RUA_BOA_VISTA_200', 'Sede - Rua Boa Vista, 200'),
    ('SEDE_RUA_LIBERO_BADARO_616', 'Sede - Rua Líbero Badaró, 616'),
    ('BRASILIA_NUCLEO_DE_2_INSTA', 'Brasília - Núcleo de 2ª Instância')
  ) AS u (codigo, nome);

-- Perfis padrão. PORTAL: receber e conferir as notas. PORTAL_ACESSOS: dar e tirar o acesso dos
-- fornecedores. PORTAL_DOCUMENTOS: definir os documentos que cada contrato pede.
INSERT INTO comum.perfil_acesso (perfil_id, area, nivel)
SELECT p.id, n.area, n.nivel
  FROM comum.perfil p
  JOIN (VALUES ('MASTER', 'PORTAL', 'COMPLETO'), ('MASTER', 'PORTAL_ACESSOS', 'COMPLETO'),
               ('GESTOR', 'PORTAL', 'COMPLETO'), ('GESTOR', 'PORTAL_ACESSOS', 'COMPLETO'),
               ('DIRETOR_CONTRATOS', 'PORTAL', 'COMPLETO'), ('DIRETOR_CONTRATOS', 'PORTAL_ACESSOS', 'COMPLETO'),
               ('OPERADOR', 'PORTAL', 'EDICAO'),
               ('CONSULTA', 'PORTAL', 'CONSULTA'), ('AUDITORIA', 'PORTAL', 'CONSULTA'),
               ('AUDITORIA', 'PORTAL_ACESSOS', 'CONSULTA'),
               ('MASTER', 'PORTAL_DOCUMENTOS', 'COMPLETO'), ('GESTOR', 'PORTAL_DOCUMENTOS', 'COMPLETO'),
               ('DIRETOR_CONTRATOS', 'PORTAL_DOCUMENTOS', 'COMPLETO'), ('OPERADOR', 'PORTAL_DOCUMENTOS', 'CONSULTA'),
               ('CONSULTA', 'PORTAL_DOCUMENTOS', 'CONSULTA'), ('AUDITORIA', 'PORTAL_DOCUMENTOS', 'CONSULTA')) AS n (codigo, area, nivel)
    ON n.codigo = p.codigo;
