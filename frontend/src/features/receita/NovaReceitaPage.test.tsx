import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import {
  createMemoryHistory,
  createRootRoute,
  createRoute,
  createRouter,
  Outlet,
  RouterProvider,
} from '@tanstack/react-router'
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { NovaReceitaPage } from './NovaReceitaPage'

const respostas: Record<string, unknown> = {
  '/api/v1/unidades-gestoras': [{ id: 1, codigo: '420101', nome: 'DEFENSORIA GERAL' }],
  '/api/v1/naturezas-receita': [{ id: 1, codigo: '1122.01.11', descricao: 'TAXA FAJ' }],
  '/api/v1/fontes-recurso': [{ id: 2, codigo: '002.001.055', descricao: 'TX EXTRAJUD' }],
}

function renderizar() {
  const raiz = createRootRoute({ component: Outlet })
  const nova = createRoute({ getParentRoute: () => raiz, path: '/receitas/nova', component: NovaReceitaPage })
  const lista = createRoute({ getParentRoute: () => raiz, path: '/receitas', component: () => <p>lista</p> })
  const router = createRouter({
    routeTree: raiz.addChildren([nova, lista]),
    history: createMemoryHistory({ initialEntries: ['/receitas/nova'] }),
  })
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
}

describe('NovaReceitaPage', () => {
  afterEach(() => vi.restoreAllMocks())

  it('valida os campos obrigatórios antes de enviar', async () => {
    const fetch = vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) =>
      new Response(JSON.stringify(respostas[String(url)] ?? [])),
    )
    renderizar()
    fireEvent.click(await screen.findByRole('button', { name: 'Salvar' }))

    expect(await screen.findByText('Informe a Unidade Gestora')).toBeInTheDocument()
    expect(screen.getByText('Informe a natureza de receita')).toBeInTheDocument()
    expect(screen.getByText('Informe o valor')).toBeInTheDocument()
    expect(fetch).not.toHaveBeenCalledWith('/api/v1/arrecadacoes', expect.anything())
  })

  it('envia a receita e mostra a mensagem de erro da API', async () => {
    const fetch = vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
      if (String(url) === '/api/v1/arrecadacoes' && init?.method === 'POST') {
        return new Response(JSON.stringify({ detail: 'Já existe receita lançada nesta UG com o documento D1.' }), {
          status: 422,
        })
      }
      return new Response(JSON.stringify(respostas[String(url)] ?? []))
    })
    renderizar()

    await screen.findByRole('option', { name: '420101 - DEFENSORIA GERAL' })
    fireEvent.change(screen.getByLabelText(/Unidade Gestora/), { target: { value: '1' } })
    fireEvent.change(screen.getByLabelText(/Data do crédito/), { target: { value: '2026-11-10' } })
    fireEvent.change(screen.getByLabelText(/Natureza de receita/), { target: { value: '1' } })
    fireEvent.change(screen.getByLabelText(/Fonte de recurso/), { target: { value: '2' } })
    fireEvent.change(screen.getByLabelText(/Número do documento/), { target: { value: 'D1' } })
    fireEvent.change(screen.getByLabelText(/Valor/), { target: { value: '1.234,56' } })
    fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(await screen.findByText('Já existe receita lançada nesta UG com o documento D1.')).toBeInTheDocument()
    const envio = fetch.mock.calls.find(([url]) => String(url) === '/api/v1/arrecadacoes')!
    expect(JSON.parse(String(envio[1]!.body))).toMatchObject({
      unidadeGestoraId: 1,
      dataCredito: '2026-11-10',
      competencia: 11,
      naturezaId: 1,
      fonteId: 2,
      valor: 1234.56,
      tipoDocumento: 'DEPOSITO',
      numeroDocumento: 'D1',
    })
    await waitFor(() => expect(screen.getByRole('button', { name: 'Salvar' })).toBeEnabled())
  })
})
