<script setup lang="ts">
import type { EChartsOption } from 'echarts'
import { BarChart } from 'echarts/charts'
import { GridComponent, LegendComponent, TooltipComponent } from 'echarts/components'
import { use } from 'echarts/core'
import { CanvasRenderer } from 'echarts/renderers'
import { computed } from 'vue'
import VChart from 'vue-echarts'
import { formatarMoeda } from '../receita/formato'
import { type AnoCusto, type Grupo, GRUPOS } from './imoveis'
import { dicaGrafico, textoGrafico } from '../../tema/graficos'
import { cores } from '../../tema/temas'

use([CanvasRenderer, BarChart, GridComponent, LegendComponent, TooltipComponent])

/** Custo da Unidade por ano, empilhado por grupo (custeio em cima de investimento). */
const props = defineProps<{ anos: AnoCusto[] }>()
const compacto = new Intl.NumberFormat('pt-BR', { notation: 'compact', maximumFractionDigits: 1 })

const opcoes = computed<EChartsOption>(() => {
  const anos = [...props.anos].sort((a, b) => a.ano - b.ano)
  return {
    textStyle: textoGrafico(),
    animationDuration: 300,
    legend: { top: 0, left: 0, icon: 'roundRect', textStyle: { color: cores.texto } },
    grid: { left: 72, right: 16, top: 40, bottom: 32 },
    tooltip: { ...dicaGrafico(), trigger: 'axis', valueFormatter: (v) => (typeof v === 'number' ? formatarMoeda(v) : '—') },
    xAxis: {
      type: 'category',
      data: anos.map((a) => String(a.ano)),
      axisLabel: { color: cores.textoSecundario },
      axisLine: { lineStyle: { color: cores.divisoria } },
      axisTick: { show: false },
    },
    yAxis: {
      type: 'value',
      axisLabel: { color: cores.textoSecundario, formatter: (v: number) => (v === 0 ? '0' : `R$ ${compacto.format(v)}`) },
      splitLine: { lineStyle: { color: cores.divisoria } },
    },
    series: (Object.keys(GRUPOS) as Grupo[]).map((g) => ({
      name: GRUPOS[g].rotulo,
      type: 'bar' as const,
      stack: 'custo',
      data: anos.map((a) => a.porGrupo[g] ?? 0),
      itemStyle: { color: GRUPOS[g].cor },
      barMaxWidth: 40,
    })),
  }
})
</script>

<template>
  <v-chart class="grafico" :option="opcoes" autoresize role="img" aria-label="Custo da Unidade por ano e grupo" />
</template>

<style scoped>
.grafico { height: 320px; width: 100%; }
</style>
