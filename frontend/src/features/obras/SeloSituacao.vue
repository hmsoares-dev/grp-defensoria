<script setup lang="ts">
import { GRUPOS_SITUACAO, type GrupoSituacao } from './obras'

/** Selo com o grupo da situação atual da obra (em execução, atrasada, paralisada, encerrada). */
defineProps<{ grupo: GrupoSituacao; descricao?: string | null }>()
</script>

<template>
  <q-chip
    dense
    square
    outline
    :color="GRUPOS_SITUACAO[grupo].cor"
    :icon="GRUPOS_SITUACAO[grupo].icone"
    :title="descricao ?? undefined"
    class="q-ma-none"
  >
    {{ GRUPOS_SITUACAO[grupo].rotulo }}
  </q-chip>
</template>
