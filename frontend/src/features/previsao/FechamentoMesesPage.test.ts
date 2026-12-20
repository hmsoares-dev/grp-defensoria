import { fireEvent, screen, waitFor } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar, respostaAdministrador, usuarioTeste } from '../../test/renderizar'
import FechamentoMesesPage from './FechamentoMesesPage.vue'

describe('FechamentoMesesPage', () => {
  afterEach(() => vi.restoreAllMocks())

  it('mostra os 12 meses e fecha um mês', async () => {
    const ano = new Date().getFullYear()
    const meses = (fechadoJan: boolean) =>
      Array.from({ length: 12 }, (_, i) => ({
        mes: i + 1,
        fechado: i === 0 && fechadoJan,
        alteradoPor: i === 0 && fechadoJan ? 'admin' : null,
        alteradoEm: i === 0 && fechadoJan ? `${ano}-02-01T10:00:00Z` : null,
      }))
    const fetch = vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
      const admin = respostaAdministrador(url)
      if (admin) return admin
      if (init?.method === 'PUT') return new Response(JSON.stringify(meses(true)))
      if (String(url).startsWith('/api/v1/meses-receita?')) return new Response(JSON.stringify(meses(false)))
      return new Response('[]')
    })
    await renderizar(FechamentoMesesPage, { rota: '/cadastros/fechamento-meses' })

    expect(await screen.findAllByText('Aberto')).toHaveLength(12)
    await fireEvent.click(await screen.findByRole('button', { name: 'Fechar Janeiro' }))
    await waitFor(() => {
      const envio = fetch.mock.calls.find(([, init]) => init?.method === 'PUT')
      expect(String(envio?.[0])).toBe(`/api/v1/meses-receita/${ano}/1`)
      expect(JSON.parse(String(envio?.[1]?.body))).toEqual({ fechado: true })
    })
  })

  it('sem a tarefa "Fechamento de meses" no perfil, só mostra a situação', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) => {
      if (String(url).endsWith('/usuario-atual')) return new Response(JSON.stringify(usuarioTeste('GESTOR')))
      if (String(url).startsWith('/api/v1/meses-receita?')) {
        return new Response(JSON.stringify(Array.from({ length: 12 }, (_, i) => ({ mes: i + 1, fechado: false }))))
      }
      return new Response('[]')
    })
    await renderizar(FechamentoMesesPage, { rota: '/cadastros/fechamento-meses' })
    expect(await screen.findAllByText('Aberto')).toHaveLength(12)
    expect(screen.queryByRole('button', { name: 'Fechar Janeiro' })).not.toBeInTheDocument()
  })
})
