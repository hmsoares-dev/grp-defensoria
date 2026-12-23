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

## Números que não existem

| Número | Motivo |
|---|---|
| V14, V15 | Reservados em 18/12/2026 para o módulo Atas de Registro de Preço enquanto ele era feito em paralelo com Despesa sem contrato (V16). As atas entraram na `main` depois, já como V17, e V14/V15 nunca foram usados. |

O Flyway aceita lacunas na numeração; esta tabela existe só para ninguém procurar arquivos que nunca existiram.
