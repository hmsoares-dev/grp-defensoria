<script setup lang="ts">
import { type EstadoTermo, SITUACOES_TERMO } from './equipamentos'

/** Onde está a assinatura do termo, com o número do SEI ou o aviso de atraso. */
defineProps<{ estado: EstadoTermo | null; sei?: string | null }>()
</script>

<template>
  <span v-if="estado">
    {{ SITUACOES_TERMO[estado.situacao] }}<template v-if="estado.envio && (estado.situacao === 'AGUARDANDO' || estado.situacao === 'RECUSADO')">: {{ estado.envio.nome }}</template>
    <template v-if="sei"> ({{ sei }})</template>
    <q-badge v-if="estado.falta === 'ATRASADO'" color="negative" label="Atrasado" class="q-ml-xs" />
  </span>
  <span v-else-if="sei">{{ sei }}</span>
</template>
