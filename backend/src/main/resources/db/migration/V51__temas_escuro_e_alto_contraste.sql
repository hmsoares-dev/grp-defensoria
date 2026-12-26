-- Temas escuro e de alto contraste (pedido de Henrique em 26/12/2026): cada usuário escolhe o seu.
CREATE TABLE comum.preferencia_tema (
    login         VARCHAR(100)  PRIMARY KEY,
    tema          VARCHAR(30)   NOT NULL,
    alterado_em   TIMESTAMPTZ   NOT NULL DEFAULT now()
);
COMMENT ON TABLE comum.preferencia_tema IS 'Tema das telas escolhido por cada usuário; quem não escolheu usa o claro';

-- Quais temas estão disponíveis e as cores de cada um são regras do sistema: as cores são uma proposta, ainda sem a
-- validação da Comunicação, e o Administrador troca em Tabelas, com início, fim e histórico.
INSERT INTO comum.regra_vigencia (regra, valor, inicio, motivo, criado_por) VALUES
    ('TEMA_ESCURO_DISPONIVEL', 'PERMITE', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('TEMA_ALTO_CONTRASTE_DISPONIVEL', 'PERMITE', DATE '2000-01-01', 'Regra inicial do GRP.', 'migracao'),
    ('TEMA_ESCURO_COR_FUNDO', '#121A17', DATE '2000-01-01', 'Cor inicial do GRP, a validar com a Comunicação.', 'migracao'),
    ('TEMA_ESCURO_COR_FUNDO_DESTAQUE', '#1B2621', DATE '2000-01-01', 'Cor inicial do GRP, a validar com a Comunicação.', 'migracao'),
    ('TEMA_ESCURO_COR_TEXTO', '#E6EDE9', DATE '2000-01-01', 'Cor inicial do GRP, a validar com a Comunicação.', 'migracao'),
    ('TEMA_ESCURO_COR_TEXTO_SECUNDARIO', '#B4C0BA', DATE '2000-01-01', 'Cor inicial do GRP, a validar com a Comunicação.', 'migracao'),
    ('TEMA_ESCURO_COR_TEXTO_VERDE', '#A9D98A', DATE '2000-01-01', 'Cor inicial do GRP, a validar com a Comunicação.', 'migracao'),
    ('TEMA_ESCURO_COR_PRIMARIO', '#8FD3B6', DATE '2000-01-01', 'Cor inicial do GRP, a validar com a Comunicação.', 'migracao'),
    ('TEMA_ESCURO_COR_TEXTO_SOBRE_PRIMARIO', '#0B2019', DATE '2000-01-01', 'Cor inicial do GRP, a validar com a Comunicação.', 'migracao'),
    ('TEMA_ESCURO_COR_INTERFACE', '#7DBE4E', DATE '2000-01-01', 'Cor inicial do GRP, a validar com a Comunicação.', 'migracao'),
    ('TEMA_ESCURO_COR_ALERTA', '#FF9C85', DATE '2000-01-01', 'Cor inicial do GRP, a validar com a Comunicação.', 'migracao'),
    ('TEMA_ESCURO_COR_BORDA', '#4A5C53', DATE '2000-01-01', 'Cor inicial do GRP, a validar com a Comunicação.', 'migracao'),
    ('TEMA_ALTO_CONTRASTE_COR_FUNDO', '#000000', DATE '2000-01-01', 'Cor inicial do GRP, a validar com a Comunicação.', 'migracao'),
    ('TEMA_ALTO_CONTRASTE_COR_FUNDO_DESTAQUE', '#141414', DATE '2000-01-01', 'Cor inicial do GRP, a validar com a Comunicação.', 'migracao'),
    ('TEMA_ALTO_CONTRASTE_COR_TEXTO', '#FFFFFF', DATE '2000-01-01', 'Cor inicial do GRP, a validar com a Comunicação.', 'migracao'),
    ('TEMA_ALTO_CONTRASTE_COR_TEXTO_SECUNDARIO', '#E6E6E6', DATE '2000-01-01', 'Cor inicial do GRP, a validar com a Comunicação.', 'migracao'),
    ('TEMA_ALTO_CONTRASTE_COR_TEXTO_VERDE', '#9DFF70', DATE '2000-01-01', 'Cor inicial do GRP, a validar com a Comunicação.', 'migracao'),
    ('TEMA_ALTO_CONTRASTE_COR_PRIMARIO', '#FFE600', DATE '2000-01-01', 'Cor inicial do GRP, a validar com a Comunicação.', 'migracao'),
    ('TEMA_ALTO_CONTRASTE_COR_TEXTO_SOBRE_PRIMARIO', '#000000', DATE '2000-01-01', 'Cor inicial do GRP, a validar com a Comunicação.', 'migracao'),
    ('TEMA_ALTO_CONTRASTE_COR_INTERFACE', '#7CFF4D', DATE '2000-01-01', 'Cor inicial do GRP, a validar com a Comunicação.', 'migracao'),
    ('TEMA_ALTO_CONTRASTE_COR_ALERTA', '#FFA391', DATE '2000-01-01', 'Cor inicial do GRP, a validar com a Comunicação.', 'migracao'),
    ('TEMA_ALTO_CONTRASTE_COR_BORDA', '#FFFFFF', DATE '2000-01-01', 'Cor inicial do GRP, a validar com a Comunicação.', 'migracao');
