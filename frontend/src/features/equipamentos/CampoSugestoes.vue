<script setup lang="ts">
import { computed } from 'vue'

/** Texto livre com as sugestões de uma lista de Tabelas. Com "varios", cada sugestão entra depois da vírgula. */
const props = defineProps<{ rotulo: string; sugestoes: string[]; maximo: number; varios?: boolean }>()
const texto = defineModel<string | null>({ default: null })

const partes = computed(() => (texto.value ?? '').split(',').map((p) => p.trim()).filter(Boolean))
const marcada = (s: string) => (props.varios ? partes.value.includes(s) : texto.value === s)
function alternar(s: string) {
  if (!props.varios) texto.value = marcada(s) ? null : s
  else texto.value = (marcada(s) ? partes.value.filter((p) => p !== s) : [...partes.value, s]).join(', ')
}
</script>

<template>
  <div>
    <q-input v-model="texto" :label="rotulo" :maxlength="maximo" outlined dense />
    <div v-if="sugestoes.length" class="sugestoes" role="group" :aria-label="`Sugestões: ${rotulo}`">
      <button v-for="s in sugestoes" :key="s" type="button" :class="{ marcada: marcada(s) }" :aria-pressed="marcada(s)" @click="alternar(s)">{{ s }}</button>
    </div>
  </div>
</template>

<style scoped>
.sugestoes { display: flex; flex-wrap: wrap; gap: 6px; margin-top: 6px; }
.sugestoes button {
  font: inherit; font-size: 0.8rem; color: inherit; background: transparent; border: 1px solid var(--grp-borda); border-radius: 12px; padding: 2px 10px; cursor: pointer;
}
.sugestoes .marcada { border-color: var(--grp-interface); box-shadow: inset 0 0 0 1px var(--grp-interface); font-weight: 600; }
</style>
