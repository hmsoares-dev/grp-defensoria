import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar, usuarioTeste } from '../../test/renderizar'
import PropostasPage from './PropostasPage.vue'

// o gráfico (canvas) não roda no jsdom: troca pelo nome do tipo escolhido
vi.mock('vue-echarts', () => ({
  default: { props: ['option'], template: '<div data-testid="grafico">{{ option.series.length }} séries</div>' },
}))

const ref = (id: number, codigo: string, descricao = `DESC ${codigo}`) => ({ id, codigo, descricao })
const linha = {
  propostaId: 5,
  unidadeGestora: ref(1, '420101', 'Defensoria Geral'),
  programaTrabalho: '03.092.4800.5600',
  funcao: ref(1, '03'),
  subfuncao: ref(2, '092'),
  programa: ref(3, '4800'),
  acao: ref(4, '5600', 'Assistência jurídica'),
  natureza: ref(5, '3.1.90.11', 'VENCIMENTOS'),
  fonte: ref(1, '001.001.001', 'Tesouro'),
  pos: 1000000,
  ploa: 900000,
  loa: 950000,
}
const comparacao = {
  exercicio: 2027,
  temLoa: true,
  situacaoLoa: 'PUBLICADA',
  linhas: [linha],
  totalPos: 1000000,
  totalPloa: 900000,
  totalLoa: 950000,
}

function api() {
  return vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
    const u = String(url)
    if (u.endsWith('/usuario-atual')) return new Response(JSON.stringify(usuarioTeste('GESTOR', 'g')))
    if (u.endsWith('/loas')) return new Response(JSON.stringify([{ exercicio: 2027, situacao: 'PUBLICADA' }]))
    if (u.endsWith('/propostas-orcamentarias/2027')) {
      return init?.method === 'PUT' ? new Response(null, { status: 204 }) : new Response(JSON.stringify(comparacao))
    }
    return new Response('[]')
  })
}

describe('PropostasPage', () => {
  afterEach(() => vi.restoreAllMocks())

  it('mostra os totais e a comparação por grupo de despesa', async () => {
    api()
    await renderizar(PropostasPage)
    expect(await screen.findByText('Pessoal e encargos sociais')).toBeInTheDocument()
    expect(screen.getByText('R$ 1.000.000,00')).toBeInTheDocument()
    expect(screen.getByText('−10,0% em relação à POS')).toBeInTheDocument()
    const tabela = screen.getByRole('table')
    expect(within(tabela).getAllByText('− 100.000,00')).toHaveLength(2) // Governo cortou 100 mil
    expect(within(tabela).getAllByText('+ 50.000,00')).toHaveLength(2) // ALESP devolveu 50 mil
  })

  it('troca para gráfico e escolhe o tipo', async () => {
    api()
    await renderizar(PropostasPage)
    await screen.findByText('Pessoal e encargos sociais')
    await fireEvent.click(screen.getByRole('button', { name: /Gráfico/ }))
    expect(await screen.findByTestId('grafico')).toHaveTextContent('3 séries')
    await fireEvent.click(screen.getByRole('radio', { name: /Cascata/ }))
    expect(screen.getByRole('radio', { name: /Cascata/ })).toHaveAttribute('aria-checked', 'true')
    expect(screen.getByTestId('grafico')).toHaveTextContent('2 séries')
  })

  it('o Gestor altera a POS e a PLOA de uma dotação', async () => {
    const fetch = api()
    await renderizar(PropostasPage)
    await screen.findByText('Pessoal e encargos sociais')
    await fireEvent.click(screen.getByRole('tab', { name: /Valores por dotação/ }))
    await fireEvent.click(await screen.findByText('03.092.4800.5600'))
    const pos = await screen.findByLabelText('POS (R$)')
    expect(pos).toHaveValue('1.000.000,00')
    await fireEvent.update(screen.getByLabelText('PLOA (R$)'), '880.000,00')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))
    await waitFor(() => {
      const put = fetch.mock.calls.find(([, i]) => i?.method === 'PUT')
      expect(put).toBeTruthy()
      expect(JSON.parse(String(put![1]!.body))).toMatchObject({ unidadeGestoraId: 1, naturezaId: 5, pos: 1000000, ploa: 880000 })
    })
    expect(await screen.findByText(/POS e PLOA de 03.092.4800.5600 · 3.1.90.11 salvas/)).toBeInTheDocument()
  })
})
