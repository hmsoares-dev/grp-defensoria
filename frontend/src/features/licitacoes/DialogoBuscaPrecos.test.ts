import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { afterEach, expect, it, vi } from 'vitest'
import { renderizar, usuarioTeste } from '../../test/renderizar'
import DialogoBuscaPrecos from './DialogoBuscaPrecos.vue'

const preco = (n: number, extra: Record<string, unknown> = {}) => ({
  data: `2026-11-1${n}`, orgao: `ÓRGÃO ${n}`, municipio: null, uf: 'SP', fornecedor: 'Móveis Ltda', documento: '90550101000129', descricao: 'CADEIRA',
  marca: 'Boa', quantidade: 10, unidade: 'UNIDADE', valorUnitario: 100 * n, origem: `ÓRGÃO ${n} (SP)`, referencia: `Compras.gov.br, compra ${n}, item 1`, incluido: false, ...extra,
})
const item = { id: 5, numeroItem: 1, tipo: 'MATERIAL', codigoCatalogo: '150001', descricao: 'Cadeira', unidadeMedida: 'Unidade', pdmCodigo: '13836', pdmNome: 'CADEIRA', cotacoes: [] }

afterEach(() => vi.restoreAllMocks())

it('busca, avisa unidades diferentes e inclui só os preços marcados', async () => {
  const pedidos: string[] = []
  const lotes: unknown[] = []
  vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
    const u = String(url)
    if (init?.method === 'POST') {
      lotes.push(JSON.parse(String(init.body)))
      return new Response('{}', { status: 201 })
    }
    if (u.includes('/precos-publicos')) {
      pedidos.push(u)
      return new Response(JSON.stringify({
        precos: [preco(1), preco(2), preco(3, { unidade: 'CAIXA 2 UN' }), preco(4, { incluido: true })],
        total: 40, desde: '2025-12-30', brasil: u.includes('brasil=true'), podeAmpliar: true,
      }))
    }
    return new Response(JSON.stringify(u.endsWith('/usuario-atual') ? usuarioTeste('ADMINISTRADOR') : []))
  })
  const { emitted } = await renderizar(DialogoBuscaPrecos, { props: { processoId: 9, item } })
  await fireEvent.click(screen.getByRole('button', { name: 'Buscar' }))
  expect(await screen.findByText(/4 preços recentes, de 40 encontrados/)).toHaveTextContent('em São Paulo, em compras desde 30/12/2025')
  expect(pedidos[0]).toContain('/licitacoes/processos/9/itens/5/precos-publicos?por=ITEM&codigo=150001')
  expect(within(screen.getByText(/ÓRGÃO 4/).closest('tr')!).queryByRole('checkbox')).toBeNull()

  const incluir = screen.getByRole('button', { name: 'Incluir na pesquisa' })
  expect(incluir).toBeDisabled()
  await fireEvent.click(screen.getByRole('checkbox', { name: /100,00, ÓRGÃO 1/ }))
  await fireEvent.click(screen.getByRole('checkbox', { name: /300,00, ÓRGÃO 3/ }))
  expect(await screen.findByText(/unidades diferentes/)).toBeInTheDocument()
  await fireEvent.click(screen.getByRole('checkbox', { name: /300,00, ÓRGÃO 3/ }))
  await fireEvent.click(screen.getByRole('checkbox', { name: /200,00, ÓRGÃO 2/ }))
  await waitFor(() => expect(screen.queryByText(/unidades diferentes/)).toBeNull())
  expect(screen.getByText(/Mediana dos marcados/)).toHaveTextContent('150,00')
  await fireEvent.click(screen.getByRole('button', { name: 'Incluir 2 preço(s) na pesquisa' }))
  await waitFor(() => expect(emitted().incluidos).toEqual([[2]]))
  expect(lotes[0]).toMatchObject([
    { fonte: 'PAINEL_PRECOS', origem: 'ÓRGÃO 1 (SP)', dataCotacao: '2026-11-11', valorUnitario: 100, referencia: 'Compras.gov.br, compra 1, item 1' },
    { valorUnitario: 200 },
  ])

  await fireEvent.click(screen.getByRole('button', { name: 'Procurar no Brasil todo' }))
  await waitFor(() => expect(pedidos.at(-1)).toContain('brasil=true'))
})
