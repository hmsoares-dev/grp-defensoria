import { describe, expect, it } from 'vitest'
import { opcoesGrafico } from './graficos'

const malicioso = '<img src=x onerror=alert(1)>'
const linhas = [{ chave: '1', codigo: '3390', descricao: malicioso, pos: 10, ploa: 20, loa: 30 }]

describe('dicas dos gráficos', () => {
  it('mostram o texto do cadastro sem executar HTML', () => {
    const formatar = (tipo: 'colunas' | 'rosca', p: unknown) =>
      (opcoesGrafico(tipo, linhas).tooltip as { formatter: (p: unknown) => string }).formatter(p)
    for (const dica of [
      formatar('colunas', [{ dataIndex: 0 }]),
      formatar('rosca', { seriesName: 'LOA', name: malicioso, value: 30, percent: 100 }),
    ]) {
      expect(dica).not.toContain('<img')
      expect(dica).toContain('&lt;img')
    }
  })
})
