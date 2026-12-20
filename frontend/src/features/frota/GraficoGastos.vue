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

use([CanvasRenderer, BarChart, GridComponent, LegendComponent, TooltipComponent])

/** Gastos com transporte por mês do ano, empilhados por modo. */
const props = defineProps<{ meses: Painel['meses'] }>()

const CORES_MODO = {
  locacao: '#12493C',
  aplicativo: '#257DE0',
  combustivel: '#C27C0E',
  manutencao: '#7A5AA6',
}
const TEXTO = '#1F2A24'
const SECUNDARIO = '#5b6660'
const GRADE = '#e3e8e4'
const compacto = new Intl.NumberFormat('pt-BR', { notation: 'compact', maximumFractionDigits: 1 })

const opcoes = computed<EChartsOption>(() => {
  const serie = (nome: string, chave: keyof typeof CORES_MODO) => ({
    name: nome,
    type: 'bar' as const,
    stack: 'gasto',
    data: props.meses.map((m) => m.gasto[chave]),
    itemStyle: { color: CORES_MODO[chave] },
    barMaxWidth: 36,
  })
  return {
    textStyle: { fontFamily: 'Figtree Variable, Figtree, sans-serif', color: TEXTO },
    animationDuration: 300,
    legend: { top: 0, left: 0, icon: 'roundRect', textStyle: { color: TEXTO } },
    grid: { left: 72, right: 16, top: 40, bottom: 32 },
    tooltip: { trigger: 'axis', valueFormatter: (v) => (typeof v === 'number' ? formatarMoeda(v) : '—') },
    xAxis: {
      type: 'category',
      data: MESES.map((m) => m.slice(0, 3)),
      axisLabel: { color: SECUNDARIO },
      axisLine: { lineStyle: { color: GRADE } },
      axisTick: { show: false },
    },
    yAxis: {
      type: 'value',
      axisLabel: { color: SECUNDARIO, formatter: (v: number) => (v === 0 ? '0' : `R$ ${compacto.format(v)}`) },
      splitLine: { lineStyle: { color: GRADE } },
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
