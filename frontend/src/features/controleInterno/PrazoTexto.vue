<script setup lang="ts">
import { formatarData } from '../receita/formato'
import type { SituacaoPrazo } from './controleInterno'

/** Data do prazo com a situação escrita, para não depender só da cor. */
defineProps<{ prazo: string | null; situacao: SituacaoPrazo | null }>()
</script>

<template>
  <span class="text-no-wrap">
    <template v-if="prazo">{{ formatarData(prazo) }}</template>
    <span v-else class="texto-secundario">Sem prazo</span>
    <q-badge v-if="situacao === 'VENCIDO'" color="negative" label="Vencido" class="q-ml-xs" />
    <q-badge v-else-if="situacao === 'VENCENDO'" outline color="negative" label="Vencendo" class="q-ml-xs" />
  </span>
</template>
