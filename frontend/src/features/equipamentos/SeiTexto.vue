<script setup lang="ts">
import type { FaltaSei } from './equipamentos'

/** Número do SEI do termo ou o aviso de que falta. */
defineProps<{ sei: string | null; falta: FaltaSei | null }>()
</script>

<template>
  <span v-if="sei">{{ sei }}</span>
  <span v-else-if="falta" class="text-no-wrap">
    Falta o nº do SEI<q-badge v-if="falta === 'ATRASADO'" color="negative" label="Atrasado" class="q-ml-xs" />
  </span>
</template>
