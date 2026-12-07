# ADR 001: Stack tecnológica do GRP

**Data:** 06/12/2026 · **Situação:** aceita

## Decisão

Backend em Java (Spring Boot), frontend em React com TypeScript, banco PostgreSQL, hospedagem na AWS, login pelo AD da Defensoria via Keycloak (OpenID Connect), código no GitHub com CI no GitHub Actions.

## Motivos

- Sistema novo, sem migração de dados do sistema de despesa atual (Java/JSP/Oracle).
- PostgreSQL elimina o custo de licença do Oracle e roda gerenciado na AWS (RDS). O código usa JPA e Flyway sem recursos exclusivos de banco, para manter a portabilidade.
- React tem o maior ecossistema e o maior número de profissionais no mercado.
- Monolito modular (Spring Modulith): simples de operar agora, com fronteiras que permitem separar módulos depois.
