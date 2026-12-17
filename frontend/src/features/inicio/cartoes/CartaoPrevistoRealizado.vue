<script setup lang="ts">
import { computed } from 'vue'
import { useComparativo } from '../../previsao/previsao'
import { formatarMoeda } from '../../receita/formato'

const exercicio = new Date().getFullYear()
const { data, isLoading, isError } = useComparativo(() => ({ exercicio }))
const percentual = computed(() => data.value?.percentualRealizado ?? 0)
</script>

<template>
  <p v-if="isLoading" class="texto-secundario">Carregando…</p>
  <p v-else-if="isError" class="texto-alerta">Não foi possível carregar o previsto x realizado.</p>
  <template v-else-if="data">
    <p class="sobretitulo">Exercício {{ exercicio }}</p>
    <dl class="numeros">
      <div>
        <dt>Previsto atualizado</dt>
        <dd>{{ formatarMoeda(data.totalPrevistoAtualizado) }}</dd>
      </div>
      <div>
        <dt>Arrecadado</dt>
        <dd>{{ formatarMoeda(data.totalRealizado) }}</dd>
      </div>
    </dl>
    <q-linear-progress
      :value="Math.min(percentual, 100) / 100"
      color="secondary"
      track-color="grey-3"
      size="10px"
      rounded
      :aria-label="`Realizado ${percentual.toLocaleString('pt-BR')}% do previsto`"
    />
    <p class="q-mt-xs q-mb-none texto-verde">
      {{ data.percentualRealizado === null ? 'Sem previsão no exercício' : `${percentual.toLocaleString('pt-BR')}% realizado` }}
    </p>
  </template>
</template>
