# GRP · Defensoria Pública do Estado de São Paulo

Sistema de Gestão de Recursos Públicos da Defensoria Pública do Estado de São Paulo.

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
backend/    API Java, um pacote por módulo (comum, receita, orcamento, contratos, obras, frota, imoveis, unidades, licitacoes, portal, equipamentos, controleinterno, tabelas)
frontend/   Aplicação Vue 3 + Quasar (telas em src/features/<módulo>; o portal do fornecedor, em src/portal)
infra/      docker-compose de desenvolvimento (PostgreSQL + Keycloak)
docs/       Decisões de arquitetura (ADRs), regras do banco (docs/banco-de-dados.md) e padrão de tabelas (docs/padrao-tabelas.md)
```

## Como rodar localmente

**No Windows, o jeito mais fácil:** com o Docker Desktop instalado, dê dois cliques em `iniciar-grp.cmd` (na pasta do projeto). Ele abre o Docker se precisar, sobe banco, backend e frontend em segundo plano (pode fechar a janela depois) e abre http://localhost:5173. Logs em `logs/`. Para desligar, `parar-grp.cmd`.

### Cópia de segurança

Com o GRP rodando no computador (perfil `local`), ele copia o banco inteiro todo dia para a pasta `grp-backups`, ao lado da pasta do
projeto, e confere o arquivo. Se o GRP estiver desligado no horário, a cópia sai cerca de um minuto depois de ligar. Falha ou atraso
aparece em todas as telas do Administrador. A situação e a escolha das pastas ficam em Tabelas → Cópia de segurança; horário e tempo de guarda,
em Tabelas → Regras do sistema. Para voltar a uma cópia, dê dois cliques em `recuperar-copia.cmd`. O arquivo não tem senha.

Num servidor, a rotina nasce desligada (`GRP_COPIA_ATIVA=true` liga; exige `pg_dump` da mesma versão do banco).

Passo a passo manual:

Pré-requisitos: Java 25, Node 24, Docker.

```bash
# 1. Banco e Keycloak
docker compose -f infra/docker-compose.yml up -d

# 2. Backend (perfil "local" dispensa login)
cd backend
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
# API em http://localhost:8080/api/v1 · documentação em http://localhost:8080/swagger-ui.html
# (o Swagger só fica ligado no perfil local; em homologação, GRP_SWAGGER=true; em produção, desligado)
# (com o banco em outra máquina ou o PNCP em produção, o perfil local se recusa a subir)

# 3. Frontend
cd frontend
npm install
npm run dev
# http://localhost:5173
```

## Padrões de tela

- **Regras ajustáveis:** toda regra de negócio nova que possa mudar entra em Tabelas → Regras do sistema, com data de
  início, data de fim e histórico (enum `RegraSistema`; veja a regra 9 de `docs/banco-de-dados.md`).
- **Tabelas ordenáveis pelo cabeçalho:** toda tabela de registros, existente ou nova, ordena ao clicar no
  título da coluna (crescente, decrescente, ordem original). Use `colunasOrdenaveis` nas `q-table` e
  `ThOrdenavel` + `useOrdenacao` nas tabelas montadas à mão. Detalhes e exceções em `docs/padrao-tabelas.md`.
- Edição simultânea: toda resposta de registro editável traz `versao` (`Versao.de(entidade)`), e a tela a devolve em `putJson(caminho, dados, versao)`. Se outra pessoa gravou nesse meio-tempo, a API responde 409 e o GRP pergunta antes de gravar por cima. Guarde a versão junto com os dados ao abrir o formulário; em formulário que fica aberto na página, use `useRegistroAberto`.

## Testes

```bash
cd backend && ./mvnw verify      # unidade + integração com PostgreSQL (Testcontainers, precisa de Docker)
cd frontend && npm test          # componentes Vue (Vitest)
```

## Módulos

| Módulo | Endereço | O que faz |
|---|---|---|
| Receita | `/receita` | Receita arrecadada (inclusão, estorno, restituição e dedução em lançamento próprio, exclusão lógica em mês aberto, aviso de receita repetida), transferências do Tesouro à parte, previsão mensal (LOA + revisões), previsto × realizado, fechamento de meses (reabrir exige motivo) |
| Orçamento | `/orcamento` | LOA (despesa fixada e receita estimada), POS e PLOA com comparação, importação de PDF/Excel, créditos adicionais, remanejamentos e saldo das dotações |
| Plano de Contratações Anual (PCA) | `/pca` | Demandas das áreas e Unidades (DFD) e o plano anual: em elaboração → aprovado → publicado no PNCP. Aprovado ou publicado, fica fechado para inclusões; o publicado só é reaberto pelo Administrador ou pelo Master, com motivo |
| Licitações | `/licitacoes` | Processos de contratação com ETP, TR, pesquisa de preços (IN SEGES 65/2021), fases, resultado e publicação no PNCP |
| Contratos | `/contratos` | Contratos, aditivos e reajustes, execução financeira (empenho, NL, PD, pagamento, com reforço, anulação e estorno), aviso de vencimento do contrato e da garantia, gestores e fiscais, ocorrências, IMR/glosas, ateste (só fatura atestada pode ser paga) e sanções |
| Atas de Registro de Preço | `/atas` | Atas, itens, pedidos de consumo e contratos a partir da ata |
| Despesa sem contrato | `/despesas` | Despesas sem contrato com a mesma execução financeira dos contratos e ateste próprio (nome e cargo de quem atesta) |
| Obras | `/obras` | Cadastro no padrão TCE-SP, FARO, termo aditivo, cronograma, medições, diário, recebimento e arquivos JSON do Audesp |
| Frota | `/frota` | Atestados das Unidades, veículos, revisões e reparos, painel do DIM |
| Imóveis | `/imoveis` | Locações, contas, AVCB/alvarás, vistorias, gastos de adaptação e custo por Unidade |
| Unidades da Defensoria | `/unidades` | Cadastro das Unidades e das Regionais: endereço completo, Regional, Unidade em que fica e histórico das mudanças. Usado por contratos (gestores e fiscais), imóveis, frota e portal |
| Portal do fornecedor | `/portal-fornecedor` | Notas fiscais e demais documentos enviados pelos fornecedores, por contrato e mês (conferir ou devolver) e quem tem acesso ao portal. O fornecedor usa outra página, `/portal/` |
| Licenças e equipamentos | `/equipamentos` | Licenças de software, celulares, modems e outros equipamentos (tipos e campos definidos em Tabelas): com quem está cada um, saldo e validade das licenças, termos de recebimento e de devolução enviados para a pessoa assinar em `/meus-termos` |
| Controle Interno | `/controle-interno` | Apontamentos do TCE-SP (com processo, prazo, providências e repetição de um ano para outro), pedidos extraordinários e prestação de contas anual por Unidade Gestora |
| Tabelas | `/tabelas` | Unidades Gestoras, naturezas, fontes, classificações do orçamento, listas de apoio e regras do sistema |
| Perfis | `/perfis` | Perfis de acesso e usuários |
| Auditoria | `/auditoria` | Trilha de alterações, estornos, exclusões e mudanças de perfil de todos os módulos |

## Perfis de acesso

Desde a migração V29, o acesso é configurado na tela **Perfis**: cada perfil tem, por módulo ou por tarefa
(fechamento de meses, exclusão de lançamentos, publicar LOA/efetivar créditos, importar LOA/POS/PLOA etc.),
um destes níveis: **Apenas consulta**, **Consulta, inclusão e alteração** ou **Acesso completo** (excluir exige
acesso completo). Perfis que já vêm prontos: Administrador, Master (acesso completo a tudo, menos Tabelas), Gestor, Operador, Operador de Contratos, Diretor de Contratos,
Requisitante de demandas, Controle Interno e Corregedoria e Consulta.
Cada perfil tem um "grupo no login" para ligá-lo a um grupo do AD. As regras de cada endereço da API ficam em
`comum/acesso/RegrasDeAcesso.java`; no frontend, o menu e as telas mostram só o que o perfil enxerga.

## Consultas a sites públicos e leitura da nota

O servidor do GRP precisa alcançar estes sites. Se um deles estiver fora do ar, a pessoa digita à mão.

| Para quê | Site | Trocar o endereço |
|---|---|---|
| Preços pagos por outros órgãos e catálogo | `dadosabertos.compras.gov.br` | `grp.compras.endereco` |
| CNPJ (cadastro da Receita Federal) e CEP, segunda opção | `brasilapi.com.br` | `grp.consultas.brasil-api` |
| CEP | `viacep.com.br` | `grp.consultas.via-cep` |

- Só o número consultado sai do GRP. O Administrador liga e desliga em Tabelas → Regras do sistema → Preenchimento automático.
- A busca de preços (`PesquisaPrecosService`) usa as regras de Licitações: validade do painel de preços, onde procurar e quantos mostrar.
- `comum/nota/LeitorNotaFiscal` lê o XML da NF-e, da NFS-e nacional, da cidade de São Paulo e do padrão ABRASF, no ateste e no
  portal. Não confere a assinatura digital nem se a nota continua válida na Fazenda ou na prefeitura.
- `comum/nota/LeitorNotaPdf` lê os mesmos dados no texto do PDF, pelos nomes dos campos e pela chave de acesso. O que não acha,
  ou acha com dois valores, fica em branco. No portal, o PDF da nota é conferido ao ser escolhido: sem CNPJ e valor em texto, é
  tratado como imagem e recusado (regra "PDF com texto"). A leitura se desliga em "Preencher pelo PDF da nota fiscal".

## Portal do fornecedor

- Página separada (`/portal/`, código em `frontend/src/portal`), com login próprio por e-mail e senha. A Defensoria gera
  um link de convite em Portal do fornecedor → Acesso dos fornecedores; o GRP não envia e-mail.
- A API do fornecedor é só `/api/v1/portal/**`, com filtro de segurança próprio (`portal/api/SegurancaPortal.java`): a
  sessão dele não abre nenhum outro endereço, e o login de servidor não abre o portal.
- A consulta de pagamentos nasce fechada. Para liberar: Tabelas → Regras do sistema → "Consulta de pagamentos pelo
  fornecedor". Lá também ficam o aviso dos documentos que faltam, o tamanho dos arquivos, o PDF com texto e as regras de senha.
- Cada contrato pede os próprios documentos: os tipos são criados em Tabelas → Tipos de documento do portal e escolhidos em
  Portal do fornecedor → Documentos por contrato, com mês de início e de fim. Contrato sem definição aceita todos os tipos.
- Para publicar na internet: exponha somente `/portal/`, `/assets/` e `/api/v1/portal/**`, com HTTPS (o cookie exige) e
  limite de tentativas por endereço IP no servidor de entrada. **Nunca** exponha o perfil `local`, que não pede login.

## Importações e arquivos gerados

- **LOA, POS e PLOA:** Orçamento → Lei Orçamentária → Importar (PDF no leiaute da LOA; POS também em Excel).
  O sistema mostra a conferência antes de gravar e guarda o arquivo original. Só quem tem a tarefa de importar.
- **Audesp (TCE-SP):** em Obras, cada obra gera os arquivos JSON do Audesp e a atualização semestral gera um `.zip`
  com todas. Os códigos Audesp do município e da entidade ficam no cadastro da Unidade Gestora (Tabelas).

- **PNCP:** o PCA (módulo PCA) e cada processo (módulo Licitações) têm a aba PNCP com a prévia do que será enviado
  e o histórico de envios. O servidor usa `GRP_PNCP_AMBIENTE` (`TREINAMENTO`, padrão, ou `PRODUCAO`),
  `GRP_PNCP_USUARIO` e `GRP_PNCP_SENHA` (usuário de sistema do órgão no PNCP). O CNPJ e o código de cada UG no
  PNCP (a UASG do Compras.gov.br) ficam em Licitações → Integração com o PNCP, onde também se carregam do Compras.gov.br (dados
  abertos) as classes de material e os grupos de serviço, obrigatórios em cada item do PCA, e os PDMs (Padrão
  Descritivo de Material) para a pesquisa do código.
- **Anexos e arquivos guardados:** só PDF, Word, Excel (ou os equivalentes do LibreOffice) e imagem PNG ou JPG. Toda
  tela que guarda arquivo passa por `ArquivoRecebido.conferir`, que olha o conteúdo e define o tipo, e devolve o arquivo
  por `ArquivoGuardado`. No frontend, use `ARQUIVOS_ACEITOS` de `componentes/arquivos.ts`.

## Pendências

- Acertar com a TI a integração da sessão com o portal Defensoria Online.
