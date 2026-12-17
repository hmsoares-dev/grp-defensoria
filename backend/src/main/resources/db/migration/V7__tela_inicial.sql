-- Tela inicial do GRP (pedido de Henrique, 17/12/2026): cada usuário escolhe as informações
-- e os atalhos que ficam fixados na sua tela inicial. Os itens são identificados por
-- "<módulo>.<item>" (ex.: receita.previsto-realizado); a lista de itens fica no frontend.

CREATE TABLE comum.preferencia_tela_inicial (
    login         VARCHAR(100)  PRIMARY KEY,
    cartoes       VARCHAR(2000) NOT NULL DEFAULT '',
    atalhos       VARCHAR(2000) NOT NULL DEFAULT '',
    alterado_em   TIMESTAMPTZ   NOT NULL DEFAULT now()
);

COMMENT ON TABLE comum.preferencia_tela_inicial IS 'Informações (cartões) e atalhos fixados por cada usuário na tela inicial, na ordem escolhida';
COMMENT ON COLUMN comum.preferencia_tela_inicial.cartoes IS 'Identificadores separados por vírgula, na ordem de exibição';
COMMENT ON COLUMN comum.preferencia_tela_inicial.atalhos IS 'Identificadores separados por vírgula, na ordem de exibição';
