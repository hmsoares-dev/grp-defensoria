import type { EChartsOption } from 'echarts'
import { format } from 'echarts/core'
import { formatarMoeda } from '../receita/formato'
import { ETAPAS, type LinhaComparada } from './propostas'

export type TipoGrafico = 'colunas' | 'barras' | 'evolucao' | 'variacao' | 'cascata' | 'rosca'

export const TIPOS_GRAFICO: { value: TipoGrafico; label: string; icone: string; ajuda: string }[] = [
  { value: 'colunas', label: 'Colunas agrupadas', icone: 'sym_r_bar_chart', ajuda: 'POS, PLOA e LOA lado a lado em cada item.' },
  { value: 'barras', label: 'Barras horizontais', icone: 'sym_r_align_horizontal_left', ajuda: 'Melhor para nomes longos e muitos itens.' },
  { value: 'evolucao', label: 'Evolução por etapa', icone: 'sym_r_show_chart', ajuda: 'Uma linha por item, da POS à LOA.' },
  { value: 'variacao', label: 'Variação entre etapas', icone: 'sym_r_compare_arrows', ajuda: 'Quanto o Governo e a ALESP mudaram em cada item.' },
  { value: 'cascata', label: 'Cascata (POS → LOA)', icone: 'sym_r_waterfall_chart', ajuda: 'Do total proposto ao total aprovado, com os cortes e acréscimos.' },
  { value: 'rosca', label: 'Participação (rosca)', icone: 'sym_r_donut_large', ajuda: 'Quanto cada item representa do total em cada etapa.' },
]

/**
 * Paleta categórica para itens (validada para daltonismo); ordem fixa, sem repetir. Começa por cores que não são
 * as de POS/PLOA/LOA, para não confundir item com etapa.
 */
const CATEGORICAS = ['#6a4ce2', '#f2a600', '#008a17', '#ee7fac', '#257de0', '#ec4647', '#00b894', '#f47230']
const OUTROS = '#9aa39e'
const TEXTO = '#1F2A24'
const TEXTO_SECUNDARIO = '#5b6660'
const GRADE = '#e3e8e4'
const AUMENTO = '#3E6B1F'
const CORTE = '#A1260D'

const compacto = new Intl.NumberFormat('pt-BR', { notation: 'compact', maximumFractionDigits: 1 })
const eixoValor = (v: number) => (v === 0 ? '0' : `R$ ${compacto.format(v)}`)
const sinal = (v: number) => `${v > 0 ? '+ ' : v < 0 ? '− ' : ''}${formatarMoeda(Math.abs(v))}`

/** Os textos dos cadastros entram na dica como texto, nunca como HTML. */
const texto = (s: string) => format.encodeHTML(s)

const base: EChartsOption = {
  textStyle: { fontFamily: 'Figtree Variable, Figtree, sans-serif', color: TEXTO },
  animationDuration: 300,
}

const eixoNumerico = {
  type: 'value' as const,
  axisLabel: { formatter: eixoValor, color: TEXTO_SECUNDARIO },
  splitLine: { lineStyle: { color: GRADE } },
}

const eixoCategorias = (nomes: string[]) => ({
  type: 'category' as const,
  data: nomes,
  axisLabel: { color: TEXTO, width: 140, overflow: 'truncate' as const },
  axisLine: { lineStyle: { color: GRADE } },
  axisTick: { show: false },
})

const legenda = { top: 0, left: 0, right: 0, icon: 'roundRect', textStyle: { color: TEXTO } }
/** Legenda de itens: quebra em várias linhas e corta nomes longos (o nome inteiro aparece ao passar o mouse). */
const legendaItens = { ...legenda, tooltip: { show: true }, textStyle: { color: TEXTO, width: 230, overflow: 'truncate' as const } }

/** Rótulo curto do item (código e parte da descrição) para os eixos. */
export function nomeCurto(l: LinhaComparada): string {
  return l.descricao && l.codigo !== l.descricao ? `${l.codigo} ${l.descricao}` : l.codigo
}

/** Até 7 itens (os maiores na LOA, ou na POS se não houver LOA) + "Outros", para não repetir cores. */
export function principais(linhas: LinhaComparada[], limite = 8): LinhaComparada[] {
  if (linhas.length <= limite) return linhas
  const peso = (l: LinhaComparada) => l.loa || l.ploa || l.pos
  const ordenadas = [...linhas].sort((a, b) => peso(b) - peso(a))
  const resto = ordenadas.slice(limite - 1)
  const outros = resto.reduce(
    (acc, l) => ({ ...acc, pos: acc.pos + l.pos, ploa: acc.ploa + l.ploa, loa: acc.loa + l.loa }),
    { chave: 'outros', codigo: 'Outros', descricao: `${resto.length} itens`, pos: 0, ploa: 0, loa: 0 },
  )
  return [...ordenadas.slice(0, limite - 1), outros]
}

function tooltipEtapas(linhas: LinhaComparada[]) {
  return {
    trigger: 'axis' as const,
    axisPointer: { type: 'shadow' as const },
    formatter: (params: unknown) => {
      const lista = params as { dataIndex: number }[]
      const l = linhas[lista[0]?.dataIndex ?? 0]
      if (!l) return ''
      const linhasHtml = ETAPAS.map(
        (e) => `<span style="display:inline-block;width:10px;height:10px;border-radius:3px;background:${e.cor};margin-right:6px"></span>${e.sigla}: <b>${formatarMoeda(l[e.chave])}</b>`,
      ).join('<br/>')
      return `<b>${texto(l.codigo)}</b> ${texto(l.descricao)}<br/>${linhasHtml}`
    },
  }
}

function colunas(linhas: LinhaComparada[], horizontal: boolean): EChartsOption {
  const nomes = linhas.map(nomeCurto)
  const muitas = linhas.length > 12
  return {
    ...base,
    legend: legenda,
    tooltip: tooltipEtapas(linhas),
    grid: { left: horizontal ? 160 : 70, right: 24, top: 40, bottom: !horizontal && muitas ? 70 : 40, containLabel: !horizontal },
    xAxis: horizontal ? eixoNumerico : { ...eixoCategorias(nomes), axisLabel: { color: TEXTO, width: 110, overflow: 'truncate', interval: 0, rotate: linhas.length > 5 ? 30 : 0 } },
    yAxis: horizontal ? { ...eixoCategorias(nomes), inverse: true } : eixoNumerico,
    dataZoom: !horizontal && muitas ? [{ type: 'slider', bottom: 10, height: 18, startValue: 0, endValue: 11 }] : undefined,
    series: ETAPAS.map((e) => ({
      name: e.sigla,
      type: 'bar' as const,
      data: linhas.map((l) => l[e.chave]),
      itemStyle: { color: e.cor, borderRadius: horizontal ? [0, 4, 4, 0] : [4, 4, 0, 0] },
      barGap: '10%',
      barMaxWidth: 28,
    })),
  }
}

function evolucao(linhas: LinhaComparada[]): EChartsOption {
  const itens = principais(linhas)
  return {
    ...base,
    color: itens.map((l, i) => (l.chave === 'outros' ? OUTROS : CATEGORICAS[i])),
    legend: legendaItens,
    tooltip: {
      trigger: 'axis',
      valueFormatter: (v) => formatarMoeda(Number(v)),
    },
    grid: { left: 70, right: 24, top: 90, bottom: 30, containLabel: true },
    xAxis: { ...eixoCategorias(ETAPAS.map((e) => e.sigla)), boundaryGap: false },
    yAxis: eixoNumerico,
    series: itens.map((l) => ({
      name: nomeCurto(l),
      type: 'line' as const,
      data: ETAPAS.map((e) => l[e.chave]),
      symbolSize: 8,
      lineStyle: { width: 2 },
    })),
  }
}

function variacaoEntreEtapas(linhas: LinhaComparada[]): EChartsOption {
  const nomes = linhas.map(nomeCurto)
  const series = [
    { name: 'Governo (PLOA − POS)', cor: ETAPAS[1].cor, valor: (l: LinhaComparada) => l.ploa - l.pos },
    { name: 'ALESP (LOA − PLOA)', cor: ETAPAS[2].cor, valor: (l: LinhaComparada) => l.loa - l.ploa },
  ]
  return {
    ...base,
    legend: legenda,
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' }, valueFormatter: (v) => sinal(Number(v)) },
    grid: { left: 160, right: 24, top: 40, bottom: 30 },
    xAxis: eixoNumerico,
    yAxis: { ...eixoCategorias(nomes), inverse: true },
    series: series.map((s) => ({
      name: s.name,
      type: 'bar' as const,
      data: linhas.map(s.valor),
      itemStyle: { color: s.cor, borderRadius: 4 },
      barGap: '10%',
      barMaxWidth: 22,
      markLine: { silent: true, symbol: 'none', lineStyle: { color: TEXTO_SECUNDARIO }, data: [{ xAxis: 0 }], label: { show: false } },
    })),
  }
}

/** Cascata dos totais: POS, ajuste do Governo, ajuste da ALESP e LOA. */
function cascata(linhas: LinhaComparada[]): EChartsOption {
  const pos = linhas.reduce((s, l) => s + l.pos, 0)
  const ploa = linhas.reduce((s, l) => s + l.ploa, 0)
  const loa = linhas.reduce((s, l) => s + l.loa, 0)
  const passos = [
    { nome: 'POS', base: 0, valor: pos, cor: ETAPAS[0].cor, texto: formatarMoeda(pos) },
    { nome: 'Ajuste do Governo', base: Math.min(pos, ploa), valor: Math.abs(ploa - pos), cor: ploa < pos ? CORTE : AUMENTO, texto: sinal(ploa - pos) },
    { nome: 'PLOA', base: 0, valor: ploa, cor: ETAPAS[1].cor, texto: formatarMoeda(ploa) },
    { nome: 'Ajuste da ALESP', base: Math.min(ploa, loa), valor: Math.abs(loa - ploa), cor: loa < ploa ? CORTE : AUMENTO, texto: sinal(loa - ploa) },
    { nome: 'LOA', base: 0, valor: loa, cor: ETAPAS[2].cor, texto: formatarMoeda(loa) },
  ]
  return {
    ...base,
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'shadow' },
      formatter: (params: unknown) => {
        const p = passos[(params as { dataIndex: number }[])[0]?.dataIndex ?? 0]
        return p ? `<b>${p.nome}</b><br/>${p.texto}` : ''
      },
    },
    grid: { left: 70, right: 24, top: 30, bottom: 30, containLabel: true },
    xAxis: eixoCategorias(passos.map((p) => p.nome)),
    yAxis: eixoNumerico,
    series: [
      { type: 'bar', stack: 'cascata', silent: true, itemStyle: { color: 'transparent' }, data: passos.map((p) => p.base) },
      {
        type: 'bar',
        stack: 'cascata',
        barMaxWidth: 70,
        data: passos.map((p) => ({ value: p.valor, itemStyle: { color: p.cor, borderRadius: 4 } })),
        label: {
          show: true,
          position: 'top',
          color: TEXTO,
          fontWeight: 600,
          formatter: (p: { dataIndex: number }) => passos[p.dataIndex].texto,
        },
      },
    ],
  }
}

function rosca(linhas: LinhaComparada[]): EChartsOption {
  const itens = principais(linhas)
  const cores = itens.map((l, i) => (l.chave === 'outros' ? OUTROS : CATEGORICAS[i]))
  return {
    ...base,
    color: cores,
    legend: { ...legendaItens, top: 'auto', bottom: 0 },
    tooltip: {
      trigger: 'item',
      formatter: (p: unknown) => {
        const x = p as { seriesName: string; name: string; value: number; percent: number }
        return `<b>${texto(x.seriesName)}</b><br/>${texto(x.name)}<br/>${formatarMoeda(x.value)} (${x.percent.toLocaleString('pt-BR')}%)`
      },
    },
    title: ETAPAS.map((e, i) => ({
      text: e.sigla,
      left: `${17 + i * 33}%`,
      top: '38%',
      textAlign: 'center',
      textStyle: { fontSize: 16, fontWeight: 700, color: TEXTO },
    })),
    series: ETAPAS.map((e, i) => ({
      name: e.sigla,
      type: 'pie' as const,
      radius: ['38%', '62%'],
      center: [`${17 + i * 33}%`, '41%'],
      itemStyle: { borderColor: '#fff', borderWidth: 2, borderRadius: 4 },
      label: { show: false },
      data: itens.map((l) => ({ name: nomeCurto(l), value: l[e.chave] })),
    })),
  }
}

/** Monta as opções do ECharts para o tipo de gráfico escolhido. */
export function opcoesGrafico(tipo: TipoGrafico, linhas: LinhaComparada[]): EChartsOption {
  switch (tipo) {
    case 'colunas':
      return colunas(linhas, false)
    case 'barras':
      return colunas(linhas, true)
    case 'evolucao':
      return evolucao(linhas)
    case 'variacao':
      return variacaoEntreEtapas(linhas)
    case 'cascata':
      return cascata(linhas)
    case 'rosca':
      return rosca(linhas)
  }
}

/** Altura do gráfico: as barras horizontais crescem com o número de itens. */
export function alturaGrafico(tipo: TipoGrafico, itens: number): number {
  if (tipo === 'barras') return Math.max(380, 80 + itens * 3 * 16)
  if (tipo === 'variacao') return Math.max(380, 80 + itens * 2 * 18)
  if (tipo === 'rosca' || tipo === 'evolucao') return 480
  return 420
}
