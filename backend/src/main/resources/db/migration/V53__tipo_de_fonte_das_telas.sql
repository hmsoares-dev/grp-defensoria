-- O tipo de fonte (letra) das telas passa a ser regra do sistema (pedido de Henrique em 26/12/2026). Só o
-- Administrador muda, em Tabelas, e vale para todos os usuários.
INSERT INTO comum.regra_vigencia (regra, valor, inicio, motivo, criado_por) VALUES
    ('LETRA_DAS_TELAS', 'FIGTREE', DATE '2000-01-01', 'Padrão visual da Defensoria, informado em 14/12/2026.', 'migracao');
