<script setup lang="ts">
import { computed } from 'vue'
import { useVencimentosAtas } from '../../atas/atas'
import { totalAVencer, useFaixasVencimento } from '../../contratos/contratos'

const { data, isLoading, isError } = useVencimentosAtas()
const total = computed(() => (data.value ? totalAVencer(data.value.porFaixa) : 0))
const faixas = useFaixasVencimento('ATA')
</script>

<template>
  <p v-if="isLoading" class="texto-secundario">Carregando…</p>
  <p v-else-if="isError" class="texto-alerta">Não foi possível carregar os vencimentos.</p>
  <dl v-else-if="data" class="numeros">
    <div>
      <dt>Vencem em {{ faixas ? `${faixas[0]} dias` : 'breve' }}</dt>
      <dd :class="{ 'texto-alerta': data.porFaixa.FAIXA_1 > 0 }">{{ data.porFaixa.FAIXA_1 }}</dd>
    </div>
    <div>
      <dt>{{ faixas ? `Em ${faixas[3]} dias` : 'A vencer' }}</dt>
      <dd>{{ total }}</dd>
    </div>
    <div>
      <dt>Vencidas em execução</dt>
      <dd :class="{ 'texto-alerta': data.porFaixa.VENCIDO > 0 }">{{ data.porFaixa.VENCIDO }}</dd>
    </div>
  </dl>
</template>
