<script setup lang="ts">
import type { EChartsOption } from 'echarts'
import { BarChart, LineChart } from 'echarts/charts'
import { GridComponent, LegendComponent, TooltipComponent } from 'echarts/components'
import { use } from 'echarts/core'
import { CanvasRenderer } from 'echarts/renderers'
import { computed } from 'vue'
import VChart from 'vue-echarts'
import { formatarMoeda } from '../receita/formato'
import { type MesCronograma, rotuloMes } from './obras'

use([CanvasRenderer, BarChart, LineChart, GridComponent, LegendComponent, TooltipComponent])

/** Curva S: previsto e realizado acumulados (%) em linhas e os valores de cada mês em colunas. */
const props = defineProps<{ meses: MesCronograma[]; mesAtual: string }>()

const PREVISTO = '#257de0'
const REALIZADO = '#12493C'
const TEXTO = '#1F2A24'
const SECUNDARIO = '#5b6660'
const GRADE = '#e3e8e4'
const compacto = new Intl.NumberFormat('pt-BR', { notation: 'compact', maximumFractionDigits: 1 })

const opcoes = computed<EChartsOption>(() => {
  const m = props.meses
  // depois do mês atual ainda não há realizado: a linha para no mês atual
  const realizadoAcum = m.map((x) => (x.mes <= props.mesAtual ? x.percentualRealizadoAcumulado : null))
  return {
    textStyle: { fontFamily: 'Figtree Variable, Figtree, sans-serif', color: TEXTO },
    animationDuration: 300,
    legend: { top: 0, left: 0, icon: 'roundRect', textStyle: { color: TEXTO } },
    grid: { left: 64, right: 48, top: 40, bottom: 32 },
    tooltip: {
      trigger: 'axis',
      valueFormatter: (v) => (typeof v === 'number' ? (v > 100 ? formatarMoeda(v) : `${v.toLocaleString('pt-BR')}%`) : '—'),
    },
    xAxis: {
      type: 'category',
      data: m.map((x) => rotuloMes(x.mes)),
      axisLabel: { color: SECUNDARIO },
      axisLine: { lineStyle: { color: GRADE } },
      axisTick: { show: false },
    },
    yAxis: [
      {
        type: 'value',
        axisLabel: { color: SECUNDARIO, formatter: (v: number) => (v === 0 ? '0' : `R$ ${compacto.format(v)}`) },
        splitLine: { lineStyle: { color: GRADE } },
      },
      { type: 'value', max: 100, axisLabel: { color: SECUNDARIO, formatter: '{value}%' }, splitLine: { show: false } },
    ],
    series: [
      { name: 'Previsto no mês', type: 'bar', data: m.map((x) => x.previsto), itemStyle: { color: PREVISTO, opacity: 0.35 }, barGap: '10%' },
      { name: 'Medido no mês', type: 'bar', data: m.map((x) => x.realizado), itemStyle: { color: REALIZADO, opacity: 0.45 } },
      { name: 'Previsto acumulado (%)', type: 'line', yAxisIndex: 1, data: m.map((x) => x.percentualPrevistoAcumulado), lineStyle: { color: PREVISTO, width: 2, type: 'dashed' }, itemStyle: { color: PREVISTO }, symbolSize: 6 },
      { name: 'Medido acumulado (%)', type: 'line', yAxisIndex: 1, data: realizadoAcum, lineStyle: { color: REALIZADO, width: 3 }, itemStyle: { color: REALIZADO }, symbolSize: 7 },
    ],
  }
})
</script>

<template>
  <figure class="q-ma-none" aria-label="Curva S: previsto e medido acumulados">
    <VChart :option="opcoes" style="height: 320px" autoresize :update-options="{ notMerge: true }" />
  </figure>
</template>
