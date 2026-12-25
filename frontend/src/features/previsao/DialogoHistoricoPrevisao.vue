<script setup lang="ts">
import { computed } from 'vue'
import PainelHistoricoPrevisao from './PainelHistoricoPrevisao.vue'

const props = defineProps<{ previsaoId: number | null }>()
const emit = defineEmits<{ fechar: [] }>()

const aberto = computed({
  get: () => props.previsaoId !== null,
  set: (v) => {
    if (!v) emit('fechar')
  },
})
</script>

<template>
  <q-dialog v-model="aberto">
    <q-card class="dialogo" role="dialog" aria-labelledby="titulo-historico">
      <q-card-section class="row items-start justify-between no-wrap">
        <div>
          <p class="sobretitulo">Receita prevista</p>
          <h2 id="titulo-historico" class="titulo-dialogo">Histórico da previsão</h2>
        </div>
        <q-btn v-close-popup flat round dense icon="sym_r_close" aria-label="Fechar" />
      </q-card-section>
      <q-card-section v-if="previsaoId !== null" class="q-pt-none">
        <PainelHistoricoPrevisao :previsao-id="previsaoId" mostrar-resumo @excluida="emit('fechar')" />
      </q-card-section>
    </q-card>
  </q-dialog>
</template>

<style scoped>
.dialogo { width: 100%; max-width: 820px; }
</style>
