import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { TabelaClassificacao } from './TabelaClassificacao'

const fontes = [{ id: 1, codigo: '001.001.001', descricao: 'TESOURO DO ESTADO GERAL' }]

function renderizar() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <TabelaClassificacao titulo="Fontes de recurso" caminho="/fontes-recurso" tipo="fonte" />
    </QueryClientProvider>,
  )
}

describe('Adicionar na tabela de classificação', () => {
  afterEach(() => vi.restoreAllMocks())

  it('abre o pop-up, valida o código e salva a nova fonte', async () => {
    const fetch = vi.spyOn(globalThis, 'fetch').mockImplementation(async (_url, init) => {
      if (init?.method === 'POST') {
        return new Response(JSON.stringify({ id: 2, codigo: '999.888.777', descricao: 'CONVÊNIO X' }), { status: 201 })
      }
      return new Response(JSON.stringify(fontes))
    })
    renderizar()
    await screen.findByText('001.001.001')

    fireEvent.click(screen.getByRole('button', { name: 'Adicionar' }))
    expect(screen.getByRole('dialog', { name: 'Adicionar fonte de recurso' })).toBeInTheDocument()

    fireEvent.change(screen.getByLabelText(/Código/), { target: { value: '99' } })
    fireEvent.change(screen.getByLabelText(/Descrição/), { target: { value: 'Convênio X' } })
    fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))
    expect(await screen.findByText('Use o formato 000.000.000')).toBeInTheDocument()

    fireEvent.change(screen.getByLabelText(/Código/), { target: { value: '999.888.777' } })
    fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))

    expect(await screen.findByText('Código 999.888.777 incluído com sucesso.')).toBeInTheDocument()
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    const post = fetch.mock.calls.find(([, init]) => init?.method === 'POST')
    expect(JSON.parse(String(post?.[1]?.body))).toEqual({ codigo: '999.888.777', descricao: 'Convênio X' })
  })

  it('mostra a mensagem do servidor quando o código já existe', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (_url, init) => {
      if (init?.method === 'POST') {
        return new Response(JSON.stringify({ detail: 'Já existe fonte de recurso com o código 001.001.001.' }), {
          status: 422,
        })
      }
      return new Response(JSON.stringify(fontes))
    })
    renderizar()
    await screen.findByText('001.001.001')

    fireEvent.click(screen.getByRole('button', { name: 'Adicionar' }))
    fireEvent.change(screen.getByLabelText(/Código/), { target: { value: '001.001.001' } })
    fireEvent.change(screen.getByLabelText(/Descrição/), { target: { value: 'Repetida' } })
    fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))

    await waitFor(() =>
      expect(screen.getByRole('alert')).toHaveTextContent('Já existe fonte de recurso com o código 001.001.001.'),
    )
    expect(screen.getByRole('dialog')).toBeInTheDocument()
  })
})
