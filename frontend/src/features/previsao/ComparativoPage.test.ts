import { screen } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar } from '../../test/renderizar'
import ComparativoPage from './ComparativoPage.vue'

const ref = (id: number, codigo: string) => ({ id, codigo, descricao: `DESC ${codigo}` })

describe('ComparativoPage', () => {
  afterEach(() => vi.restoreAllMocks())

  it('mostra previsto, realizado, diferença e percentual, inclusive receita sem previsão', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) => {
      if (String(url).startsWith('/api/v1/previsoes-receita/comparativo?')) {
        return new Response(
          JSON.stringify({
            exercicio: 2026,
            ate: '2026-12-15',
            linhas: [
              {
                unidadeGestora: ref(2, '420030'),
                natureza: ref(2, '1321.00.11'),
                fonte: ref(1, '001.001.001'),
                previstoInicial: 100000,
                previstoAtualizado: 110000,
                realizado: 33000,
                diferenca: -77000,
                percentualRealizado: 30,
              },
              {
                unidadeGestora: ref(2, '420030'),
                natureza: ref(2, '1321.00.11'),
                fonte: ref(2, '002.001.055'),
                previstoInicial: 0,
                previstoAtualizado: 0,
                realizado: 500,
                diferenca: 500,
                percentualRealizado: null,
              },
            ],
            totalPrevistoInicial: 100000,
            totalPrevistoAtualizado: 110000,
            totalRealizado: 33500,
            totalDiferenca: -76500,
            percentualRealizado: 30.45,
            totalBruto: 33500, totalRestituicoes: 0, totalDeducoes: 0, totalTransferencias: 0,
          }),
        )
      }
      return new Response('[]')
    })
    await renderizar(ComparativoPage, { rota: '/previsoes/comparativo' })

    expect(await screen.findByText('Realizado até 15/12/2026')).toBeInTheDocument()
    expect(screen.getByText('30,5% da previsão atualizada')).toBeInTheDocument()
    expect(screen.getByText('Falta arrecadar')).toBeInTheDocument()
    expect(screen.getByText('30,0%')).toBeInTheDocument()
    expect(screen.getByText('sem previsão')).toBeInTheDocument()
    expect(screen.getByText('Total')).toBeInTheDocument()
  })
})
