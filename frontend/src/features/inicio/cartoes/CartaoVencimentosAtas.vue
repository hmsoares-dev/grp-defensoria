<script setup lang="ts">
import { computed } from 'vue'
import { useVencimentosAtas } from '../../atas/atas'

const { data, isLoading, isError } = useVencimentosAtas()
const total = computed(() => {
  const f = data.value?.porFaixa
  return f ? f.ATE_30_DIAS + f.DE_31_A_75_DIAS + f.DE_76_A_120_DIAS + f.DE_121_A_150_DIAS : 0
})
</script>

<template>
  <p v-if="isLoading" class="texto-secundario">Carregando…</p>
  <p v-else-if="isError" class="texto-alerta">Não foi possível carregar os vencimentos.</p>
  <dl v-else-if="data" class="numeros">
    <div>
      <dt>Vencem em 30 dias</dt>
      <dd :class="{ 'texto-alerta': data.porFaixa.ATE_30_DIAS > 0 }">{{ data.porFaixa.ATE_30_DIAS }}</dd>
    </div>
    <div>
      <dt>Em 150 dias</dt>
      <dd>{{ total }}</dd>
    </div>
    <div>
      <dt>Vencidas em execução</dt>
      <dd :class="{ 'texto-alerta': data.porFaixa.VENCIDO > 0 }">{{ data.porFaixa.VENCIDO }}</dd>
    </div>
  </dl>
</template>
