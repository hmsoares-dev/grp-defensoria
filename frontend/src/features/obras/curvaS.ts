import type { EChartsOption } from 'echarts'
import { formatarMoeda } from '../receita/formato'
import { type MesCronograma, rotuloMes } from './obras'

const PREVISTO = '#257de0'
const REALIZADO = '#12493C'
const TEXTO = '#1F2A24'
const SECUNDARIO = '#5b6660'
const GRADE = '#e3e8e4'
const compacto = new Intl.NumberFormat('pt-BR', { notation: 'compact', maximumFractionDigits: 1 })

const emReais = { valueFormatter: (v: unknown) => (typeof v === 'number' ? formatarMoeda(v) : '—') }
const emPercentual = {
  valueFormatter: (v: unknown) => (typeof v === 'number' ? `${v.toLocaleString('pt-BR', { maximumFractionDigits: 2 })}%` : '—'),
}

/** Curva S: colunas em reais (eixo da esquerda) e linhas em % acumulado (eixo da direita). */
export function opcoesCurvaS(m: MesCronograma[], mesAtual: string): EChartsOption {
  // depois do mês atual ainda não há realizado: a linha para no mês atual
  const realizadoAcum = m.map((x) => (x.mes <= mesAtual ? x.percentualRealizadoAcumulado : null))
  return {
    textStyle: { fontFamily: 'Figtree Variable, Figtree, sans-serif', color: TEXTO },
    animationDuration: 300,
    legend: { top: 0, left: 0, icon: 'roundRect', textStyle: { color: TEXTO } },
    grid: { left: 64, right: 48, top: 40, bottom: 32 },
    // o formato vem de cada série: R$ 80,00 numa coluna não pode aparecer como 80%
    tooltip: { trigger: 'axis' },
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
      { name: 'Previsto no mês', type: 'bar', tooltip: emReais, data: m.map((x) => x.previsto), itemStyle: { color: PREVISTO, opacity: 0.35 }, barGap: '10%' },
      { name: 'Medido no mês', type: 'bar', tooltip: emReais, data: m.map((x) => x.realizado), itemStyle: { color: REALIZADO, opacity: 0.45 } },
      { name: 'Previsto acumulado (%)', type: 'line', yAxisIndex: 1, tooltip: emPercentual, data: m.map((x) => x.percentualPrevistoAcumulado), lineStyle: { color: PREVISTO, width: 2, type: 'dashed' }, itemStyle: { color: PREVISTO }, symbolSize: 6 },
      { name: 'Medido acumulado (%)', type: 'line', yAxisIndex: 1, tooltip: emPercentual, data: realizadoAcum, lineStyle: { color: REALIZADO, width: 3 }, itemStyle: { color: REALIZADO }, symbolSize: 7 },
    ],
  }
}
