<script setup lang="ts">
import { computed } from 'vue'
import type { EstadoOrdenacao } from './ordenacao'

/**
 * Título de coluna ordenável para q-markup-table. Mesmo visual e comportamento
 * das colunas ordenáveis da q-table: clique (ou Enter) alterna crescente,
 * decrescente e ordem original. Veja docs/padrao-tabelas.md.
 */
const props = withDefaults(
  defineProps<{
    ordenacao: EstadoOrdenacao
    chave: string
    alinhar?: 'left' | 'right' | 'center'
  }>(),
  { alinhar: 'left' },
)

const ativa = computed(() => props.ordenacao.chave === props.chave)
const ariaSort = computed(() =>
  ativa.value ? (props.ordenacao.descendente ? 'descending' : 'ascending') : 'none',
)
</script>

<template>
  <th
    :class="['sortable', 'th-ordenavel', `text-${alinhar}`, { sorted: ativa, 'sort-desc': ativa && ordenacao.descendente }]"
    :aria-sort="ariaSort"
    tabindex="0"
    title="Clique para ordenar"
    @click="ordenacao.ordenar(chave)"
    @keydown.enter.prevent="ordenacao.ordenar(chave)"
    @keydown.space.prevent="ordenacao.ordenar(chave)"
  >
    <q-icon v-if="alinhar === 'right'" name="sym_r_arrow_upward" :class="`q-table__sort-icon q-table__sort-icon--${alinhar}`" />
    <slot />
    <q-icon v-if="alinhar !== 'right'" name="sym_r_arrow_upward" :class="`q-table__sort-icon q-table__sort-icon--${alinhar}`" />
  </th>
</template>
