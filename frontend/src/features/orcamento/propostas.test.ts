import { describe, expect, it } from 'vitest'
import { alturaGrafico, opcoesGrafico, principais, TIPOS_GRAFICO } from './graficos'
import { agrupar, formatarVariacao, type LinhaProposta, variacao } from './propostas'

const ref = (id: number, codigo: string, descricao = `DESC ${codigo}`) => ({ id, codigo, descricao })
const linha = (natureza: string, ug: string, pos: number | null, ploa: number | null, loa: number | null): LinhaProposta => ({
  propostaId: 1,
  versao: 'PropostaOrcamentaria:1:0',
  unidadeGestora: ref(Number(ug), ug, `UG ${ug}`),
  programaTrabalho: '03.092.4800.5600',
  funcao: ref(1, '03'),
  subfuncao: ref(2, '092'),
  programa: ref(3, '4800'),
  acao: ref(4, '5600', 'Assistência jurídica'),
  natureza: ref(natureza.length, natureza),
  fonte: ref(1, '001.001.001'),
  pos,
  ploa,
  loa,
})

const linhas = [
  linha('3.1.90.11', '420101', 1000, 900, 950),
  linha('3.1.90.13', '420101', 200, 200, 200),
  linha('3.3.90.39', '420031', 300, null, null),
  linha('4.4.90.52', '420031', null, null, 30),
]

describe('agrupar', () => {
  it('soma por grupo de despesa (vazio conta como zero)', () => {
    expect(agrupar(linhas, 'GRUPO')).toEqual([
      { chave: '3.1', codigo: '3.1', descricao: 'Pessoal e encargos sociais', pos: 1200, ploa: 1100, loa: 1150 },
      { chave: '3.3', codigo: '3.3', descricao: 'Outras despesas correntes', pos: 300, ploa: 0, loa: 0 },
      { chave: '4.4', codigo: '4.4', descricao: 'Investimentos', pos: 0, ploa: 0, loa: 30 },
    ])
  })

  it('soma por Unidade Gestora', () => {
    const r = agrupar(linhas, 'UG')
    expect(r.map((l) => [l.codigo, l.pos, l.loa])).toEqual([
      ['420031', 300, 30],
      ['420101', 1200, 1150],
    ])
  })
})

describe('variação', () => {
  it('calcula o percentual e não divide por zero', () => {
    expect(variacao(1000, 900)).toBeCloseTo(-10)
    expect(variacao(0, 30)).toBeNull()
    expect(formatarVariacao(-10)).toBe('−10,0%')
    expect(formatarVariacao(5.55)).toBe('+5,6%')
    expect(formatarVariacao(null)).toBe('—')
  })
})

describe('gráficos', () => {
  const agrupadas = agrupar(linhas, 'GRUPO')

  it('monta todos os tipos de gráfico', () => {
    for (const t of TIPOS_GRAFICO) expect(opcoesGrafico(t.value, agrupadas).series).toBeTruthy()
  })

  it('colunas têm uma série por etapa, na ordem POS, PLOA, LOA', () => {
    const series = opcoesGrafico('colunas', agrupadas).series as { name: string; data: number[] }[]
    expect(series.map((s) => s.name)).toEqual(['POS', 'PLOA', 'LOA'])
    expect(series[2].data).toEqual([1150, 0, 30])
  })

  it('cascata vai da POS à LOA pelos ajustes do Governo e da ALESP', () => {
    const series = opcoesGrafico('cascata', agrupadas).series as { data: (number | { value: number })[] }[]
    const valores = series[1].data.map((d) => (typeof d === 'number' ? d : d.value))
    // POS 1500, Governo −400, PLOA 1100, ALESP +80, LOA 1180
    expect(valores).toEqual([1500, 400, 1100, 80, 1180])
    expect(series[0].data).toEqual([0, 1100, 0, 1100, 0])
  })

  it('junta o que passa de 8 itens em "Outros"', () => {
    const muitas = Array.from({ length: 12 }, (_, i) => ({ chave: `${i}`, codigo: `${i}`, descricao: '', pos: i, ploa: i, loa: i }))
    const r = principais(muitas)
    expect(r).toHaveLength(8)
    expect(r[7]).toMatchObject({ codigo: 'Outros', loa: 0 + 1 + 2 + 3 + 4 })
  })

  it('barras horizontais crescem com o número de itens', () => {
    expect(alturaGrafico('barras', 30)).toBeGreaterThan(alturaGrafico('barras', 3))
  })
})
