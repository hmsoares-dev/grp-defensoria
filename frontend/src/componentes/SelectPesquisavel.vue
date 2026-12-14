<script setup lang="ts">
import { computed, ref } from 'vue'

export interface Opcao {
  value: number | string
  label: string
}

const props = defineProps<{ opcoes: Opcao[]; rotulo: string; vazio?: string }>()
const modelo = defineModel<number | string | null>({ default: null })

const termo = ref('')
const filtradas = computed(() => {
  const t = termo.value.trim().toLowerCase()
  return t ? props.opcoes.filter((o) => o.label.toLowerCase().includes(t)) : props.opcoes
})

function filtrar(valor: string, atualizar: (fn: () => void) => void) {
  atualizar(() => {
    termo.value = valor
  })
}
</script>

<template>
  <q-select
    v-model="modelo"
    :options="filtradas"
    :label="rotulo"
    emit-value
    map-options
    use-input
    fill-input
    hide-selected
    input-debounce="0"
    outlined
    dense
    clearable
    clear-icon="sym_r_close"
    @filter="filtrar"
  >
    <template #no-option>
      <q-item>
        <q-item-section class="texto-secundario">{{ vazio ?? 'Nada encontrado' }}</q-item-section>
      </q-item>
    </template>
  </q-select>
</template>
