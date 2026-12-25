<script setup lang="ts">
import { BarChart } from 'echarts/charts'
import { GridComponent, LegendComponent, TooltipComponent } from 'echarts/components'
import { use } from 'echarts/core'
import { CanvasRenderer } from 'echarts/renderers'
import { computed } from 'vue'
import VChart from 'vue-echarts'
import type { LinhaMensal } from '../previsao/previsao'
import { opcoesReceitaMensal } from './graficoReceita'

use([CanvasRenderer, BarChart, GridComponent, LegendComponent, TooltipComponent])

const props = defineProps<{ meses: LinhaMensal[]; mesAtual: number }>()
const opcoes = computed(() => opcoesReceitaMensal(props.meses, props.mesAtual))
</script>

<template>
  <figure class="q-ma-none" aria-label="Receita prevista e arrecadada em cada mês. Os números estão em Previsto x realizado.">
    <VChart :option="opcoes" style="height: 300px" autoresize :update-options="{ notMerge: true }" />
  </figure>
</template>
