# ADR-002 · Frontend em Vue 3 + Quasar

Data: 2026-12-14 · Situação: aceita · Substitui a parte de frontend da ADR-001

## Decisão

O frontend passa de React para **Vue 3 + Quasar 2**, com build **Vite** e **TypeScript**, para seguir o padrão dos demais sistemas da Defensoria (pasta digital, peticionamento eproc).

## Padrão visual

- Fonte: Figtree como padrão. O Administrador pode trocar a de todas as telas em Tabelas > Regras do sistema > Aparência, entre as de `frontend/src/tema/letras.ts` (empacotadas no app, sem depender de CDN). Em tela, herdar a fonte ou usar `var(--grp-letra)`; em gráfico, `textoGrafico()`.
- Ícones: Material Symbols Rounded (`icon="sym_r_..."`).
- Tema claro (`frontend/src/tema/temas.ts`):
  - Verde institucional `#12493C`: botão primário com texto branco, contorno de foco e títulos.
  - Verde de interface `#5E9A33`: só ícones, bordas e destaques. Nunca em texto nem em rótulo de botão (contraste abaixo do mínimo).
  - Texto `#1F2A24`; texto e links em verde `#3E6B1F`; alerta `#A1260D`.
  - Fundo branco ou creme `#FAFFE6`, sem gradiente.
- Temas: cada usuário escolhe claro, escuro ou alto contraste no botão Aparência, e a escolha fica em `comum.preferencia_tema`. As cores do claro começam no padrão acima; as dos outros são uma proposta, ainda sem a validação da Comunicação. As cores dos três ficam em Tabelas > Regras do sistema > Aparência (com vigência e histórico) e chegam ao frontend em `/usuario-atual`. A API recusa cor com contraste abaixo de 4,5 (claro e escuro) ou 7 (alto contraste) em texto.
- Cor nova em tela: usar as variáveis `--grp-*` ou as cores de marca do Quasar, nunca um código fixo. Em gráfico, ler de `cores` (`temas.ts`) dentro do `computed`, para acompanhar a troca de tema. As cores de apoio dos gráficos ficam em `temas.ts`.

## Consequências

- A API do backend não mudou.
- Testes de tela com Vitest + Testing Library (Vue).
