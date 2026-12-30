<script setup lang="ts">
import { formatarData } from '../receita/formato'
import type { Validade } from './equipamentos'

/** Fim da validade com a situação escrita, para não depender só da cor. */
defineProps<{ fim: string | null; validade: Validade | null }>()
</script>

<template>
  <span class="text-no-wrap">
    <template v-if="fim">{{ formatarData(fim) }}</template>
    <span v-else class="texto-secundario">Não vence</span>
    <q-badge v-if="validade === 'VENCIDA'" color="negative" label="Vencida" class="q-ml-xs" />
    <q-badge v-else-if="validade === 'VENCENDO'" outline color="negative" label="Vencendo" class="q-ml-xs" />
  </span>
</template>
