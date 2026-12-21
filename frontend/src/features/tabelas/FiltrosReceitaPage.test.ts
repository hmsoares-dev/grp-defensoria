import { fireEvent, screen, waitFor } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar, respostaAdministrador } from '../../test/renderizar'
import FiltrosReceitaPage from './FiltrosReceitaPage.vue'

describe('Filtros de receita', () => {
  afterEach(() => vi.restoreAllMocks())

  it('exclui o filtro depois da confirmação', async () => {
    let filtros = [{ id: 7, nome: 'EDEPE', ativo: true, pares: [] }]
    const fetch = vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
      const admin = respostaAdministrador(url)
      if (admin) return admin
      if (init?.method === 'DELETE') {
        filtros = []
        return new Response(null, { status: 204 })
      }
      return new Response(JSON.stringify(String(url).includes('/filtros-receita') ? filtros : []))
    })
    await renderizar(FiltrosReceitaPage)

    await fireEvent.click(await screen.findByRole('button', { name: 'Excluir filtro EDEPE' }))
    await screen.findByText('Excluir o filtro “EDEPE”?')
    await fireEvent.click(screen.getByRole('button', { name: 'Excluir' }))

    expect(await screen.findByText('Filtro EDEPE excluído.')).toBeInTheDocument()
    await waitFor(() => expect(screen.getByText('Nenhum filtro cadastrado.')).toBeInTheDocument())
    expect(fetch.mock.calls.find(([, init]) => init?.method === 'DELETE')?.[0]).toBe('/api/v1/tabelas/filtros-receita/7')
  })
})
