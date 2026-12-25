import type { EChartsOption } from 'echarts'
import type { LinhaMensal } from '../previsao/previsao'
import { formatarMoeda, MESES } from './formato'

const PREVISTO = '#257de0'
const REALIZADO = '#12493C'
const TEXTO = '#1F2A24'
const SECUNDARIO = '#5b6660'
const GRADE = '#e3e8e4'
const compacto = new Intl.NumberFormat('pt-BR', { notation: 'compact', maximumFractionDigits: 1 })

/**
 * Previsto e arrecadado de cada mês, pelo mês de competência. O mês que ainda não chegou e não tem receita fica
 * sem coluna de arrecadado, em vez de aparecer como zero.
 */
export function opcoesReceitaMensal(meses: LinhaMensal[], mesAtual: number): EChartsOption {
  return {
    textStyle: { fontFamily: 'Figtree Variable, Figtree, sans-serif', color: TEXTO },
    animationDuration: 300,
    legend: { top: 0, left: 0, icon: 'roundRect', textStyle: { color: TEXTO } },
    grid: { left: 76, right: 16, top: 40, bottom: 28 },
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'shadow' },
      valueFormatter: (v) => (typeof v === 'number' ? formatarMoeda(v) : '—'),
    },
    xAxis: {
      type: 'category',
      data: meses.map((m) => MESES[m.mes - 1].slice(0, 3)),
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
      {
        name: 'Previsto (atualizado)',
        type: 'bar',
        data: meses.map((m) => m.previstoAtualizado),
        itemStyle: { color: PREVISTO, opacity: 0.45, borderRadius: [4, 4, 0, 0] },
        barGap: '10%',
        barMaxWidth: 28,
      },
      {
        name: 'Arrecadado',
        type: 'bar',
        data: meses.map((m) => (m.mes > mesAtual && m.realizado === 0 ? null : m.realizado)),
        itemStyle: { color: REALIZADO, borderRadius: [4, 4, 0, 0] },
        barMaxWidth: 28,
      },
    ],
  }
}
