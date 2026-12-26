import type { EChartsOption } from 'echarts'
import type { LinhaMensal } from '../previsao/previsao'
import { formatarMoeda, MESES } from './formato'
import { dicaGrafico, textoGrafico } from '../../tema/graficos'
import { cores } from '../../tema/temas'

const compacto = new Intl.NumberFormat('pt-BR', { notation: 'compact', maximumFractionDigits: 1 })

/**
 * Previsto e arrecadado de cada mês, pelo mês de competência. O mês que ainda não chegou e não tem receita fica
 * sem coluna de arrecadado, em vez de aparecer como zero.
 */
export function opcoesReceitaMensal(meses: LinhaMensal[], mesAtual: number): EChartsOption {
  return {
    textStyle: textoGrafico(),
    animationDuration: 300,
    legend: { top: 0, left: 0, icon: 'roundRect', textStyle: { color: cores.texto } },
    grid: { left: 76, right: 16, top: 40, bottom: 28 },
    tooltip: {
      ...dicaGrafico(),
      trigger: 'axis',
      axisPointer: { type: 'shadow' },
      valueFormatter: (v) => (typeof v === 'number' ? formatarMoeda(v) : '—'),
    },
    xAxis: {
      type: 'category',
      data: meses.map((m) => MESES[m.mes - 1].slice(0, 3)),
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
      {
        name: 'Previsto (atualizado)',
        type: 'bar',
        data: meses.map((m) => m.previstoAtualizado),
        itemStyle: { color: cores.azul, opacity: 0.45, borderRadius: [4, 4, 0, 0] },
        barGap: '10%',
        barMaxWidth: 28,
      },
      {
        name: 'Arrecadado',
        type: 'bar',
        data: meses.map((m) => (m.mes > mesAtual && m.realizado === 0 ? null : m.realizado)),
        itemStyle: { color: cores.primario, borderRadius: [4, 4, 0, 0] },
        barMaxWidth: 28,
      },
    ],
  }
}
