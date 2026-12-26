<script setup lang="ts">
import type { EChartsOption } from 'echarts'
import { BarChart } from 'echarts/charts'
import { GridComponent, LegendComponent, TooltipComponent } from 'echarts/components'
import { use } from 'echarts/core'
import { CanvasRenderer } from 'echarts/renderers'
import { computed } from 'vue'
import VChart from 'vue-echarts'
import { formatarMoeda, MESES } from '../receita/formato'
import type { Painel } from './frota'
import { dicaGrafico, textoGrafico } from '../../tema/graficos'
import { cores } from '../../tema/temas'

use([CanvasRenderer, BarChart, GridComponent, LegendComponent, TooltipComponent])

/** Gastos com transporte por mês do ano, empilhados por modo. */
const props = defineProps<{ meses: Painel['meses'] }>()

const compacto = new Intl.NumberFormat('pt-BR', { notation: 'compact', maximumFractionDigits: 1 })

const opcoes = computed<EChartsOption>(() => {
  const doModo = { locacao: cores.primario, aplicativo: cores.azul, combustivel: cores.ocre, manutencao: cores.roxo }
  const serie = (nome: string, chave: keyof typeof doModo) => ({
    name: nome,
    type: 'bar' as const,
    stack: 'gasto',
    data: props.meses.map((m) => m.gasto[chave]),
    itemStyle: { color: doModo[chave] },
    barMaxWidth: 36,
  })
  return {
    textStyle: textoGrafico(),
    animationDuration: 300,
    legend: { top: 0, left: 0, icon: 'roundRect', textStyle: { color: cores.texto } },
    grid: { left: 72, right: 16, top: 40, bottom: 32 },
    tooltip: { ...dicaGrafico(), trigger: 'axis', valueFormatter: (v) => (typeof v === 'number' ? formatarMoeda(v) : '—') },
    xAxis: {
      type: 'category',
      data: MESES.map((m) => m.slice(0, 3)),
      axisLabel: { color: cores.textoSecundario },
      axisLine: { lineStyle: { color: cores.divisoria } },
      axisTick: { show: false },
    },
    yAxis: {
      type: 'value',
      axisLabel: { color: cores.textoSecundario, formatter: (v: number) => (v === 0 ? '0' : `R$ ${compacto.format(v)}`) },
      splitLine: { lineStyle: { color: cores.divisoria } },
    },
    series: [
      serie('Locação', 'locacao'),
      serie('Aplicativo', 'aplicativo'),
      serie('Combustível', 'combustivel'),
      serie('Manutenção (próprios)', 'manutencao'),
    ],
  }
})
</script>

<template>
  <figure class="q-ma-none" aria-label="Gastos com transporte por mês">
    <VChart :option="opcoes" style="height: 300px" autoresize :update-options="{ notMerge: true }" />
  </figure>
</template>
