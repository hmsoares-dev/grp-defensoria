# GRP · Defensoria Pública do Estado de São Paulo

Sistema de Gestão de Recursos Públicos. Primeiro módulo: **Receita**.

Documento de arquitetura e modelo de dados: https://claude.ai/artifact/1zdmK9ZfW7jWKVfwxKknzD

## Stack

| Camada | Tecnologia |
|---|---|
| Backend | Java 25, Spring Boot 4.2, Spring Modulith, JPA + Flyway |
| Banco | PostgreSQL 18 |
| Frontend | Vue 3 + Quasar 2 + TypeScript, Vite, Vue Router, TanStack Query (padrão visual da Defensoria: Figtree, Material Symbols Rounded) |
| Login | Keycloak (OpenID Connect) federado ao AD da Defensoria |
| Hospedagem | AWS (ECS Fargate, RDS for PostgreSQL, S3 + CloudFront) |
| Extrato bancário | Arquivos CNAB 240 |

## Estrutura

```
backend/    API Java (módulos: comum, receita)
frontend/   Aplicação Vue 3 + Quasar
infra/      docker-compose de desenvolvimento (PostgreSQL + Keycloak)
docs/       Decisões de arquitetura (ADRs)
```

## Como rodar localmente

**No Windows, o jeito mais fácil:** com o Docker Desktop instalado, dê dois cliques em `iniciar-grp.cmd` (na pasta do projeto). Ele abre o Docker se precisar, sobe banco, backend e frontend em segundo plano (pode fechar a janela depois) e abre http://localhost:5173. Logs em `logs/`. Para desligar, `parar-grp.cmd`.

Passo a passo manual:

Pré-requisitos: Java 25, Node 24, Docker.

```bash
# 1. Banco e Keycloak
docker compose -f infra/docker-compose.yml up -d

# 2. Backend (perfil "local" dispensa login)
cd backend
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
# API em http://localhost:8080/api/v1 · documentação em http://localhost:8080/swagger-ui.html

# 3. Frontend
cd frontend
npm install
npm run dev
# http://localhost:5173
```

## Testes

```bash
cd backend && ./mvnw verify      # unidade + integração com PostgreSQL (Testcontainers, precisa de Docker)
cd frontend && npm test          # componentes Vue (Vitest)
```

## O que já existe

- Esquemas `comum` e `receita`, com carga inicial das 3 UGs do MVP (420101, 420030 e EDEPE 420031), 34 naturezas de receita e 18 fontes de recurso do sistema atual.
- API `GET /api/v1/naturezas-receita` e `GET /api/v1/fontes-recurso`, protegida por perfis (CONSULTA, OPERADOR, GESTOR, ADMINISTRADOR).
- Trilha de auditoria (criado/alterado por e em) e controle de concorrência em todas as tabelas.
- Telas de consulta de naturezas e fontes no frontend.

## Pendências

- Acertar com a TI a integração da sessão com o portal Defensoria Online.
