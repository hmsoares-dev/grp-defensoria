# ADR-002 · Frontend em Vue 3 + Quasar

Data: 2026-12-14 · Situação: aceita · Substitui a parte de frontend da ADR-001

## Decisão

O frontend passa de React para **Vue 3 + Quasar 2**, com build **Vite** e **TypeScript**, para seguir o padrão dos demais sistemas da Defensoria (pasta digital, peticionamento eproc).

## Padrão visual

- Fonte: Figtree (empacotada no app, sem depender de CDN).
- Ícones: Material Symbols Rounded (`icon="sym_r_..."`).
- Tema claro (`frontend/src/tema/temas.ts`):
  - Verde institucional `#12493C`: botão primário com texto branco, contorno de foco e títulos.
  - Verde de interface `#5E9A33`: só ícones, bordas e destaques. Nunca em texto nem em rótulo de botão (contraste abaixo do mínimo).
  - Texto `#1F2A24`; texto e links em verde `#3E6B1F`; alerta `#A1260D`.
  - Fundo branco ou creme `#FAFFE6`, sem gradiente.
- Temas escuro e alto contraste: proposta da CTI aguardando validação da Comunicação. Para incluir, acrescentar a paleta em `temas.ts`; o resto do app usa só as variáveis `--grp-*` e as cores de marca do Quasar.

## Consequências

- A API do backend não mudou.
- Testes de tela com Vitest + Testing Library (Vue).
