import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { TabelaClassificacao } from './TabelaClassificacao'

const naturezas = [
  { id: 1, codigo: '1122.01.11', descricao: 'TAXA CONTR.FUNDO ASSISTE.JUDIC.-EXTRAJUDICIAIS' },
  { id: 2, codigo: '1990.02.01', descricao: 'RECEITA DE HONORARIOS DE ADVOGADOS' },
]

function renderizar() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  return render(
    <QueryClientProvider client={client}>
      <TabelaClassificacao titulo="Naturezas de receita" caminho="/naturezas-receita" tipo="natureza" />
    </QueryClientProvider>,
  )
}

describe('TabelaClassificacao', () => {
  afterEach(() => vi.restoreAllMocks())

  it('lista e filtra os registros vindos da API', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(new Response(JSON.stringify(naturezas)))
    renderizar()

    expect(await screen.findByText('1122.01.11')).toBeInTheDocument()
    expect(screen.getByText('2 de 2 registros')).toBeInTheDocument()

    fireEvent.change(screen.getByLabelText('Pesquisar'), { target: { value: 'honorarios' } })
    expect(screen.queryByText('1122.01.11')).not.toBeInTheDocument()
    expect(screen.getByText('1 de 2 registros')).toBeInTheDocument()
  })

  it('mostra erro quando a API falha', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(new Response('', { status: 500 }))
    renderizar()
    expect(await screen.findByText(/Não foi possível carregar/)).toBeInTheDocument()
  })
})
