import type { LineSeriesOption } from 'echarts'
import { describe, expect, it } from 'vitest'
import { opcoesCurvaS } from './curvaS'
import type { MesCronograma } from './obras'

describe('Curva S', () => {
  it('mostra valores baixos em reais e só as linhas em porcentagem', () => {
    const mes = { mes: '2026-03', previsto: 80, realizado: 50, percentualPrevistoAcumulado: 40, percentualRealizadoAcumulado: 25 }
    const series = opcoesCurvaS([mes as unknown as MesCronograma], '2026-03').series as LineSeriesOption[]
    const formatar = (i: number, v: unknown) =>
      (series[i].tooltip as { valueFormatter: (v: unknown) => string }).valueFormatter(v).replace(/\s/g, ' ')
    expect(formatar(0, 80)).toBe('R$ 80,00')
    expect(formatar(1, 50)).toBe('R$ 50,00')
    expect(formatar(2, 40)).toBe('40%')
    expect(formatar(3, 25.5)).toBe('25,5%')
    expect(formatar(3, null)).toBe('—')
  })
})
