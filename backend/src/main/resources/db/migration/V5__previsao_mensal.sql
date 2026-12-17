-- Previsão de receita mês a mês e fechamento de meses (previsto e arrecadado) (decisão de Henrique, 15/12/2026).
-- A LOA e cada revisão passam a ter um valor por mês; os totais de V4 continuam sendo a soma dos meses.

CREATE TABLE receita.previsao_receita_mes (
    previsao_id  BIGINT        NOT NULL REFERENCES receita.previsao_receita (id),
    mes          SMALLINT      NOT NULL CHECK (mes BETWEEN 1 AND 12),
    valor        NUMERIC(15,2) NOT NULL CHECK (valor >= 0),
    PRIMARY KEY (previsao_id, mes)
);

CREATE TABLE receita.revisao_previsao_mes (
    revisao_id  BIGINT        NOT NULL REFERENCES receita.revisao_previsao (id),
    mes         SMALLINT      NOT NULL CHECK (mes BETWEEN 1 AND 12),
    valor       NUMERIC(15,2) NOT NULL CHECK (valor >= 0),
    PRIMARY KEY (revisao_id, mes)
);

-- Previsões já lançadas antes desta versão: o total é dividido igualmente pelos 12 meses
-- (centavos que sobram vão para dezembro)
INSERT INTO receita.previsao_receita_mes (previsao_id, mes, valor)
SELECT p.id, m.mes,
       CASE WHEN m.mes < 12 THEN trunc(p.valor_inicial / 12, 2)
            ELSE p.valor_inicial - 11 * trunc(p.valor_inicial / 12, 2) END
FROM receita.previsao_receita p CROSS JOIN generate_series(1, 12) AS m(mes);

INSERT INTO receita.revisao_previsao_mes (revisao_id, mes, valor)
SELECT r.id, m.mes,
       CASE WHEN m.mes < 12 THEN trunc(r.valor_revisado / 12, 2)
            ELSE r.valor_revisado - 11 * trunc(r.valor_revisado / 12, 2) END
FROM receita.revisao_previsao r CROSS JOIN generate_series(1, 12) AS m(mes);

-- Fechamento de meses da receita (previsto e arrecadado): sem registro = aberto.
-- Mês fechado não aceita lançamento nem mudança de valor. Só o Administrador fecha e reabre.
CREATE TABLE receita.mes_receita (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    exercicio     SMALLINT     NOT NULL,
    mes           SMALLINT     NOT NULL CHECK (mes BETWEEN 1 AND 12),
    fechado       BOOLEAN      NOT NULL,
    criado_em     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    criado_por    VARCHAR(100) NOT NULL,
    alterado_em   TIMESTAMPTZ,
    alterado_por  VARCHAR(100),
    versao        BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT uk_mes_receita UNIQUE (exercicio, mes)
);
