<script setup lang="ts">
import { BarChart, LineChart, PieChart } from 'echarts/charts'
import { DataZoomComponent, GridComponent, LegendComponent, MarkLineComponent, TitleComponent, TooltipComponent } from 'echarts/components'
import { use } from 'echarts/core'
import { CanvasRenderer } from 'echarts/renderers'
import { computed } from 'vue'
import VChart from 'vue-echarts'
import { alturaGrafico, opcoesGrafico, type TipoGrafico } from './graficos'
import type { LinhaComparada } from './propostas'

use([CanvasRenderer, BarChart, LineChart, PieChart, GridComponent, LegendComponent, TooltipComponent, TitleComponent, DataZoomComponent, MarkLineComponent])

const props = defineProps<{ tipo: TipoGrafico; linhas: LinhaComparada[]; titulo: string }>()
const opcoes = computed(() => opcoesGrafico(props.tipo, props.linhas))
const altura = computed(() => `${alturaGrafico(props.tipo, props.linhas.length)}px`)
</script>

<template>
  <figure class="grafico q-ma-none" :aria-label="titulo">
    <VChart :option="opcoes" :style="{ height: altura }" autoresize :update-options="{ notMerge: true }" />
  </figure>
</template>

<style scoped>
.grafico {
  border: 1px solid var(--grp-borda);
  border-radius: 8px;
  padding: 1rem;
  background: var(--grp-fundo);
}
</style>
