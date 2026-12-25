<script setup lang="ts">
import { BarChart, LineChart } from 'echarts/charts'
import { GridComponent, LegendComponent, TooltipComponent } from 'echarts/components'
import { use } from 'echarts/core'
import { CanvasRenderer } from 'echarts/renderers'
import { computed } from 'vue'
import VChart from 'vue-echarts'
import { opcoesCurvaS } from './curvaS'
import type { MesCronograma } from './obras'

use([CanvasRenderer, BarChart, LineChart, GridComponent, LegendComponent, TooltipComponent])

/** Curva S: previsto e realizado acumulados (%) em linhas e os valores de cada mês em colunas. */
const props = defineProps<{ meses: MesCronograma[]; mesAtual: string }>()

const opcoes = computed(() => opcoesCurvaS(props.meses, props.mesAtual))
</script>

<template>
  <figure class="q-ma-none" aria-label="Curva S: previsto e medido acumulados">
    <VChart :option="opcoes" style="height: 320px" autoresize :update-options="{ notMerge: true }" />
  </figure>
</template>
