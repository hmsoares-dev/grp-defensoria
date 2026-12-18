<script setup lang="ts">
import { computed, watch } from 'vue'
import { useLoas } from './orcamento'

/** Escolhe o exercício entre as LOAs publicadas (a execução só existe depois da publicação). */
const exercicio = defineModel<number | null>({ required: true })
const loas = useLoas()

const publicadas = computed(() => (loas.data.value ?? []).filter((l) => l.situacao === 'PUBLICADA'))
const opcoes = computed(() => publicadas.value.map((l) => ({ value: l.exercicio, label: String(l.exercicio) })))

watch(
  publicadas,
  (lista) => {
    if (exercicio.value && lista.some((l) => l.exercicio === exercicio.value)) return
    const ano = new Date().getFullYear()
    exercicio.value = lista.find((l) => l.exercicio === ano)?.exercicio ?? lista[0]?.exercicio ?? null
  },
  { immediate: true },
)

defineExpose({ carregando: computed(() => loas.isPending.value), vazio: computed(() => !loas.isPending.value && !publicadas.value.length) })
</script>

<template>
  <q-select
    v-model="exercicio"
    :options="opcoes"
    label="Exercício"
    emit-value
    map-options
    outlined
    dense
    style="min-width: 140px"
    :loading="loas.isPending.value"
    no-options-label="Nenhuma LOA publicada"
  />
</template>
