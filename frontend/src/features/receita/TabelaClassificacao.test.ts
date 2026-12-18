import { fireEvent, screen } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar, respostaAdministrador } from '../../test/renderizar'
import TabelaClassificacao from './TabelaClassificacao.vue'

const naturezas = [
  { id: 1, codigo: '1122.01.11', descricao: 'TAXA CONTR.FUNDO ASSISTE.JUDIC.-EXTRAJUDICIAIS' },
  { id: 2, codigo: '1990.02.01', descricao: 'RECEITA DE HONORARIOS DE ADVOGADOS' },
]

const props = { titulo: 'Naturezas de receita', caminho: '/naturezas-receita', tipo: 'natureza' }

describe('TabelaClassificacao', () => {
  afterEach(() => vi.restoreAllMocks())

  it('lista e filtra os registros vindos da API', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) => respostaAdministrador(url) ?? new Response(JSON.stringify(naturezas)))
    await renderizar(TabelaClassificacao, { props })

    expect(await screen.findByText('1122.01.11')).toBeInTheDocument()
    expect(screen.getByText('2 de 2 registros')).toBeInTheDocument()

    await fireEvent.update(screen.getByLabelText('Pesquisar'), 'honorarios')
    expect(screen.queryByText('1122.01.11')).not.toBeInTheDocument()
    expect(screen.getByText('1 de 2 registros')).toBeInTheDocument()
  })

  it('mostra erro quando a API falha', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) => respostaAdministrador(url) ?? new Response('', { status: 500 }))
    await renderizar(TabelaClassificacao, { props })
    expect(await screen.findByText(/Não foi possível carregar/)).toBeInTheDocument()
  })
})
