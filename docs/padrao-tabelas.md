# Padrão de tabelas: ordenar pelo cabeçalho

**Regra:** toda tabela que lista registros no GRP deve poder ser ordenada clicando no
título da coluna. Vale para as tabelas que já existem e para **toda tabela nova**.

Comportamento (igual em todas as telas):

- 1º clique no título: ordem crescente (seta para cima);
- 2º clique: ordem decrescente (seta para baixo);
- 3º clique: volta à ordem original que veio do sistema.
- Também funciona pelo teclado (Tab até o título e Enter ou Espaço).
- Texto em ordem alfabética do português (ignora acentos e maiúsculas; "item 2" vem antes de "item 10").
  Números, valores e datas pelo valor. Campos vazios ficam sempre no fim.

O código fica em `frontend/src/componentes/ordenacao.ts` e `frontend/src/componentes/ThOrdenavel.vue`.

## Tabela `q-table`

Passe as colunas por `colunasOrdenaveis`. Todas ficam ordenáveis, menos a coluna de botões
(`name: 'acoes'`), colunas sem título e as marcadas com `sortable: false`.

```ts
import { colunasOrdenaveis, compararNumeroAno } from '../../componentes/ordenacao'

const colunas = colunasOrdenaveis([
  { name: 'numero', label: 'Número/Ano', field: 'numeroFormatado', align: 'left' as const, sort: compararNumeroAno },
  { name: 'fornecedor', label: 'Fornecedor', field: (c: Contrato) => c.fornecedores[0]?.nome, align: 'left' as const },
  { name: 'situacao', label: 'Situação', field: (c: Contrato) => SITUACOES[c.situacao], align: 'left' as const },
  { name: 'valor', label: 'Valor', field: 'valor', align: 'right' as const },
  { name: 'acoes', label: 'Ações', field: 'id', align: 'right' as const, headerClasses: 'sr-only' },
])
```

Cuidados com o `field` (é o valor usado para ordenar):

- não use `field: 'id'` como “marcador” quando a célula é montada no slot `#body`: informe uma
  função que devolva o que aparece na tela (nome, descrição, data, valor);
- para códigos com rótulo (ex.: `EM_EXECUCAO`), devolva o rótulo exibido (`SITUACOES[x.situacao]`);
- datas: use o valor ISO (`2026-12-21`), não o texto formatado;
- "número/ano" (contratos, atas, processos): use `sort: compararNumeroAno` (ordena por ano e depois número).

## Tabela montada à mão (`q-markup-table` ou `<table>`)

Use `useOrdenacao` para a lista e `ThOrdenavel` no lugar de cada `<th>` ordenável:

```vue
<script setup lang="ts">
import ThOrdenavel from '../../componentes/ThOrdenavel.vue'
import { chaveNumeroAno, useOrdenacao } from '../../componentes/ordenacao'

const { linhas: veiculosOrdenados, ordenacao } = useOrdenacao(() => veiculos.value, {
  placa: (v) => v.placa,
  contrato: (v) => chaveNumeroAno(v.contrato),
  km: (v) => v.kmAtual,
})
</script>

<template>
  <q-markup-table flat bordered dense class="tabela-grp">
    <thead>
      <tr>
        <ThOrdenavel :ordenacao="ordenacao" chave="placa">Placa</ThOrdenavel>
        <ThOrdenavel :ordenacao="ordenacao" chave="contrato">Contrato</ThOrdenavel>
        <ThOrdenavel :ordenacao="ordenacao" chave="km" alinhar="right">Km</ThOrdenavel>
        <th></th> <!-- coluna de botões não ordena -->
      </tr>
    </thead>
    <tbody>
      <tr v-for="v in veiculosOrdenados" :key="v.id">…</tr>
    </tbody>
  </q-markup-table>
</template>
```

- Tabela com grupos (ex.: Unidades por regional, itens de cada pedido): crie o estado com
  `criarOrdenacao()` e ordene cada grupo com `ordenarLista(grupo, ordenacao, chaves)`.
- Não ordene pelo conteúdo de um campo que a pessoa está digitando (a linha mudaria de lugar);
  use o valor original.
- Se a tabela marcava “a primeira linha” (ex.: situação atual em negrito), compare pelo `id` do
  primeiro registro da lista original, não pela posição na tela.

## Tabelas que ficam sem ordenação (de propósito)

A ordem faz parte do conteúdo, então não se ordena pelo cabeçalho:

- matrizes e quadros fixos: matriz de permissões dos Perfis, quadro de valores do detalhe da dotação,
  meses do Previsto × realizado e da previsão mensal, contas × meses (só Conta e Total ordenam);
- sequências: cronograma e planilha orçamentária da obra (por etapa), itens da medição (por etapa),
  faixas do IMR, histórico de revisões da previsão (linha do tempo a partir da LOA);
- campos alterados dentro de um evento da Auditoria e custo por ano do imóvel.

Observação: no Painel de Auditoria, que busca os eventos página a página no servidor, a ordenação
vale para a página que está na tela.
