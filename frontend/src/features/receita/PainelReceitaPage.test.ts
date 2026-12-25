import { screen, within } from '@testing-library/vue'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { renderizar } from '../../test/renderizar'
import PainelReceitaPage from './PainelReceitaPage.vue'

vi.mock('./GraficoReceitaMensal.vue', () => ({ default: { template: '<div />' } }))

const ref = (id: number, codigo: string) => ({ id, codigo, descricao: `DESC ${codigo}` })
const linha = (fonte: number, previsto: number, realizado: number) => ({
  unidadeGestora: ref(2, '420030'), natureza: ref(1, '1321'), fonte: ref(fonte, `00${fonte}.001.001`),
  previstoInicial: previsto, previstoAtualizado: previsto, realizado, diferenca: realizado - previsto, percentualRealizado: null,
})
const mes = (n: number) => ({
  mes: n, fechado: n === 1, previstoInicial: 100, previstoAtualizado: 100, realizado: n <= 3 ? 90 : 0, diferenca: 0,
  previstoAcumulado: n * 100, realizadoAcumulado: Math.min(n, 3) * 90, percentualAcumulado: 90,
})

function api(linhas: unknown[]) {
  vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) => {
    const u = String(url)
    const totais = { exercicio: 2026, ate: '2026-04-10' }
    if (u.includes('/comparativo-mensal?')) {
      return new Response(JSON.stringify({ ...totais, meses: Array.from({ length: 12 }, (_, i) => mes(i + 1)) }))
    }
    if (u.includes('/comparativo?')) {
      return new Response(JSON.stringify({
        ...totais, linhas, totalPrevistoInicial: 1200, totalPrevistoAtualizado: 1200, totalRealizado: 270,
        totalDiferenca: -930, percentualRealizado: 22.5,
        totalBruto: 300, totalRestituicoes: 20, totalDeducoes: 10, totalTransferencias: linhas.length ? 5000 : 0,
      }))
    }
    if (u.includes('/arrecadacoes?')) return new Response(JSON.stringify({ itens: [], total: 0, pagina: 0, tamanho: 20, totalValor: 0 }))
    return new Response('[]')
  })
}

describe('PainelReceitaPage', () => {
  beforeEach(() => vi.useFakeTimers({ now: new Date(2026, 3, 10, 12), toFake: ['Date'] }))
  afterEach(() => {
    vi.useRealTimers()
    vi.restoreAllMocks()
  })

  it('mostra previsto, arrecadado, diferença até o mês, meses por fechar e o total por fonte', async () => {
    api([linha(1, 700, 200), linha(1, 100, 0), linha(2, 400, 70), linha(3, 0, 0)])
    await renderizar(PainelReceitaPage, { rota: '/receita' })

    expect(await screen.findByText('Arrecadado até 10/04/2026')).toBeInTheDocument()
    expect(screen.getByText('22,5% da previsão do ano')).toBeInTheDocument()
    expect(screen.getByText(/300,00 bruto, menos .*20,00 de restituições, menos .*10,00 de deduções/)).toBeInTheDocument()
    expect(screen.getByText('Transferências do Tesouro').parentElement).toHaveTextContent('5.000,00')
    expect(screen.getByText('Previsto até abril')).toBeInTheDocument()
    expect(screen.getByText(/130,00 abaixo do previsto/)).toBeInTheDocument()
    // janeiro está fechado e abril ainda não terminou
    expect(screen.getByText('Fevereiro, Março')).toBeInTheDocument()
    const fonte = screen.getByText('001.001.001').closest('tr')!
    expect(within(fonte).getByText(/800,00/)).toBeInTheDocument()
    expect(within(fonte).getByText('25,0%')).toBeInTheDocument()
    expect(within(screen.getByText('003.001.001').closest('tr')!).getByText('sem previsão')).toBeInTheDocument()
  })

  it('explica por onde começar quando o exercício está vazio', async () => {
    api([])
    await renderizar(PainelReceitaPage, { rota: '/receita' })
    expect(await screen.findByText(/Sem previsão nem receita lançada em 2026/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'previsão do exercício' })).toHaveAttribute('href', '/previsoes')
  })
})
