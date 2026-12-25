# Banco de dados e migrações (Flyway)

As migrações ficam em `backend/src/main/resources/db/migration` e rodam sozinhas quando o backend sobe.

## Regras

1. **Nunca alterar uma migração que já foi para a `main`.** O Flyway guarda o checksum de cada arquivo
   aplicado e o backend não sobe se o arquivo mudar. Correção sempre em uma migração nova.
2. **Chave primária das tabelas novas:** `id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY`
   (padrão SQL, o mesmo da V1). A V29 (perfis de acesso) e a V32 (auditoria) usaram `BIGSERIAL`;
   funcionam do mesmo jeito para o JPA e ficam como estão por causa da regra 1.
3. **Numeração:** pegar o próximo número livre depois do maior da `main` no momento do merge.
   Duas threads trabalhando em paralelo devem combinar o número antes de abrir o PR.
4. **Trilha de auditoria:** `comum.evento_auditoria` só aceita inclusão. Desde a V36 o banco recusa `UPDATE`,
   `DELETE` e `TRUNCATE` nela, inclusive os feitos por uma migração.
5. **Travas da Receita:** `TravaReceita` usa advisory locks do PostgreSQL para que nenhuma receita ou previsão seja
   gravada enquanto um mês é fechado ou a LOA é publicada. É um recurso próprio do PostgreSQL. Toda operação
   nova que grave receita deve chamar `paraGravar` antes de ler a situação do mês.
6. **Travas de saldo:** `TravaDeSaldo` segura, com `SELECT ... FOR NO KEY UPDATE`, o registro dono do saldo até o fim
   da transação, para que duas gravações simultâneas não gastem o mesmo valor. Chamar **antes** de carregar o registro
   e de somar o que já foi gasto, e sempre nesta ordem: documento (contrato, despesa, alteração orçamentária ou ata) e
   depois dotações. Na execução financeira use `TravaExecucao`; em outro módulo que gaste dotação,
   `OrcamentoParaContratos.travarDotacao`.
   O pagamento também gasta o saldo do ateste (`pagamento.ateste_id`): o contrato ou a despesa fica travado enquanto se
   paga e enquanto se reabre o ateste. O campo só é vazio em pagamentos anteriores à V40.
7. **Reforço, anulação e estorno:** cada ato é uma linha em `contratos.movimento_execucao`, que nunca se altera nem se
   exclui. `empenho.valor`, `empenho_mes.valor`, `nota_lancamento.valor`, `programacao_desembolso.valor` e
   `pagamento.valor_pago` guardam o valor **vigente**, já com os movimentos: as somas podem usar essas colunas direto.
   O valor original é o vigente menos os reforços mais as anulações, estornos e cancelamentos.
8. **Receita recebida e devolvida:** aqui é o contrário da regra 7. `receita.arrecadacao.valor` nunca muda, e cada
   estorno, restituição ou dedução é uma linha em `receita.movimento_receita`, com data e competência próprias. Toda
   soma de receita precisa descontar os movimentos **pela data ou competência deles** (`RealizadoPorClassificacao` e
   `TotalizadorArrecadacao` já fazem isso), para que um mês fechado não mude. `valor_devolvido` serve só para mostrar o
   que resta de cada lançamento e para o banco impedir que se devolva mais do que entrou. As linhas com
   `tipo = 'TRANSFERENCIA_TESOURO'` não têm natureza e nunca entram no Previsto x realizado.
   Em receita de ano anterior, `data_efeito` e `diminui_receita` guardam o resultado da regra 9 no dia do lançamento.
9. **Regra ajustável:** regra de negócio que pode mudar não fica fixa no código. Ela é um item do enum `RegraSistema`,
   com as opções, e uma linha em `comum.regra_vigencia` (início, fim, motivo e autor). Quem aplica chama
   `RegrasDoSistema.valor(regra, dataDoFato)` e grava o resultado no registro, para que uma mudança futura não altere
   o passado. A tela é Tabelas → Regras do sistema, e só Administrador e Administrador Geral mudam.

## Números que não existem

| Número | Motivo |
|---|---|
| V14, V15 | Reservados em 18/12/2026 para o módulo Atas de Registro de Preço enquanto ele era feito em paralelo com Despesa sem contrato (V16). As atas entraram na `main` depois, já como V17, e V14/V15 nunca foram usados. |

O Flyway aceita lacunas na numeração; esta tabela existe só para ninguém procurar arquivos que nunca existiram.
