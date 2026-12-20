import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar, respostaAdministrador } from '../../test/renderizar'
import TabelaApoio from './TabelaApoio.vue'

const itens = [
  { id: 1, tipo: 'TIPO_ADITIVO', descricao: 'Reajustamento de preços', ativo: true },
  { id: 2, tipo: 'TIPO_ADITIVO', descricao: 'Outros', ativo: true },
]

describe('TabelaApoio', () => {
  afterEach(() => vi.restoreAllMocks())

  it('exclui um tipo de aditivo e mostra o aviso quando ele já está em uso', async () => {
    const exclusoes: string[] = []
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
      const admin = respostaAdministrador(url)
      if (admin) return admin
      const u = String(url)
      if (init?.method === 'DELETE') {
        exclusoes.push(u)
        if (u.endsWith('/1')) {
          return new Response(JSON.stringify({ status: 422, detail: 'Este item já é usado em registros do sistema e não pode ser excluído.' }), {
            status: 422,
            headers: { 'Content-Type': 'application/problem+json' },
          })
        }
        return new Response(null, { status: 204 })
      }
      if (u.includes('/apoio-contratos')) return new Response(JSON.stringify(itens))
      return new Response('[]')
    })
    await renderizar(TabelaApoio, { props: { tipo: 'TIPO_ADITIVO' } })

    const botoes = await screen.findAllByRole('button', { name: /Excluir/ })
    expect(botoes).toHaveLength(2)

    await fireEvent.click(botoes[1]!)
    await fireEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Excluir' }))
    await waitFor(() => expect(exclusoes).toEqual(['/api/v1/apoio-contratos/2']))

    await fireEvent.click(botoes[0]!)
    await fireEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Excluir' }))
    expect(await screen.findByText(/já é usado em registros do sistema/)).toBeInTheDocument()
  })
})
