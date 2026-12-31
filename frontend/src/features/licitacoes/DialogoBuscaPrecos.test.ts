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

it('mostra até 4 casas e, ao trocar o código, limpa os preços e ignora a resposta atrasada', async () => {
  const espera: Record<string, () => void> = {}
  const lotes: unknown[] = []
  vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
    const u = String(url)
    if (init?.method === 'POST') {
      lotes.push(JSON.parse(String(init.body)))
      return new Response('{}', { status: 201 })
    }
    const codigo = /precos-publicos.*codigo=(\d+)/.exec(u)?.[1]
    if (!codigo) return new Response(JSON.stringify(u.endsWith('/usuario-atual') ? usuarioTeste('ADMINISTRADOR') : []))
    if (codigo !== '150001') await new Promise<void>((ok) => (espera[codigo] = ok))
    return new Response(JSON.stringify({
      precos: [preco(1, { orgao: `CÓDIGO ${codigo}`, valorUnitario: 0.011 }), preco(2, { orgao: `CÓDIGO ${codigo}`, valorUnitario: 0.0149 })],
      total: 2, desde: '2025-12-30', brasil: false, podeAmpliar: false,
    }))
  })
  await renderizar(DialogoBuscaPrecos, { props: { processoId: 9, item } })
  await fireEvent.click(screen.getByRole('button', { name: 'Buscar' }))
  await fireEvent.click(await screen.findByRole('checkbox', { name: /0,011, CÓDIGO 150001/ }))
  await fireEvent.click(screen.getByRole('checkbox', { name: /0,0149, CÓDIGO 150001/ }))
  expect(screen.getByRole('cell', { name: /^R\$\s0,0149$/ })).toBeInTheDocument()
  expect(await screen.findByText(/Mediana dos marcados/)).toHaveTextContent('0,013')

  const campo = screen.getByLabelText(/Código do item/)
  const buscar = async (codigo: string) => {
    await fireEvent.update(campo, codigo)
    await fireEvent.submit(campo.closest('form')!)
  }
  await fireEvent.update(campo, '777')
  await waitFor(() => expect(screen.queryByText(/CÓDIGO 150001/)).toBeNull())
  expect(screen.getByRole('button', { name: 'Incluir na pesquisa' })).toBeDisabled()

  await buscar('777')
  await waitFor(() => expect(espera['777']).toBeDefined())
  await buscar('888')
  await waitFor(() => expect(espera['888']).toBeDefined())
  espera['888']!()
  expect(await screen.findAllByText(/CÓDIGO 888/)).toHaveLength(2)
  espera['777']!()
  await new Promise((ok) => setTimeout(ok, 30))
  expect(screen.queryByText(/CÓDIGO 777/)).toBeNull()

  await fireEvent.click(screen.getByRole('checkbox', { name: /0,0149, CÓDIGO 888/ }))
  await fireEvent.click(screen.getByRole('button', { name: 'Incluir 1 preço(s) na pesquisa' }))
  await waitFor(() => expect(lotes).toHaveLength(1))
  expect(lotes[0]).toMatchObject([{ valorUnitario: 0.0149 }])
})
