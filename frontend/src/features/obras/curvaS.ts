import type { EChartsOption } from 'echarts'
import { formatarMoeda } from '../receita/formato'
import { type MesCronograma, rotuloMes } from './obras'
import { dicaGrafico, textoGrafico } from '../../tema/graficos'
import { cores } from '../../tema/temas'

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
    textStyle: textoGrafico(),
    animationDuration: 300,
    legend: { top: 0, left: 0, icon: 'roundRect', textStyle: { color: cores.texto } },
    grid: { left: 64, right: 48, top: 40, bottom: 32 },
    // o formato vem de cada série: R$ 80,00 numa coluna não pode aparecer como 80%
    tooltip: { ...dicaGrafico(), trigger: 'axis' },
    xAxis: {
      type: 'category',
      data: m.map((x) => rotuloMes(x.mes)),
      axisLabel: { color: cores.textoSecundario },
      axisLine: { lineStyle: { color: cores.divisoria } },
      axisTick: { show: false },
    },
    yAxis: [
      {
        type: 'value',
        axisLabel: { color: cores.textoSecundario, formatter: (v: number) => (v === 0 ? '0' : `R$ ${compacto.format(v)}`) },
        splitLine: { lineStyle: { color: cores.divisoria } },
      },
      { type: 'value', max: 100, axisLabel: { color: cores.textoSecundario, formatter: '{value}%' }, splitLine: { show: false } },
    ],
    series: [
      { name: 'Previsto no mês', type: 'bar', tooltip: emReais, data: m.map((x) => x.previsto), itemStyle: { color: cores.azul, opacity: 0.35 }, barGap: '10%' },
      { name: 'Medido no mês', type: 'bar', tooltip: emReais, data: m.map((x) => x.realizado), itemStyle: { color: cores.primario, opacity: 0.45 } },
      { name: 'Previsto acumulado (%)', type: 'line', yAxisIndex: 1, tooltip: emPercentual, data: m.map((x) => x.percentualPrevistoAcumulado), lineStyle: { color: cores.azul, width: 2, type: 'dashed' }, itemStyle: { color: cores.azul }, symbolSize: 6 },
      { name: 'Medido acumulado (%)', type: 'line', yAxisIndex: 1, tooltip: emPercentual, data: realizadoAcum, lineStyle: { color: cores.primario, width: 3 }, itemStyle: { color: cores.primario }, symbolSize: 7 },
    ],
  }
}
