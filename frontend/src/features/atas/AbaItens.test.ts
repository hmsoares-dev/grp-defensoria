import { fireEvent, screen, waitFor } from '@testing-library/vue'
import { afterEach, expect, it, vi } from 'vitest'
import { renderizar, usuarioTeste } from '../../test/renderizar'
import AbaItens from './AbaItens.vue'

afterEach(() => vi.restoreAllMocks())

it('abrir e salvar um item sem mexer mantém a quantidade e o preço acima de mil', async () => {
  const fornecedor = { id: 1, nome: 'Papelaria', documento: '90550101000129' }
  const item = {
    id: 9, fornecedor, codigoSiafisico: '1', descricao: 'Papel', especificacao: 'A4', unidadeFornecimento: { id: 2, codigo: 'UN', descricao: 'Unidade' },
    marca: null, quantidade: 1500, valorUnitario: 2350, valorTotal: 3525000, quantidadePedida: 0, saldo: 1500, versao: 'v',
  }
  const gravados: unknown[] = []
  vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
    if (init?.method === 'PUT') {
      gravados.push(JSON.parse(String(init.body)))
      return new Response(JSON.stringify(item))
    }
    const u = String(url)
    return new Response(JSON.stringify(u.endsWith('/usuario-atual') ? usuarioTeste('ADMINISTRADOR') : u.endsWith('/itens') ? [item] : []))
  })
  await renderizar(AbaItens, { props: { ata: { id: 3, fornecedores: [fornecedor] } } })
  await fireEvent.click(await screen.findByRole('button', { name: 'Alterar Papel' }))
  await fireEvent.submit((await screen.findByLabelText(/Quantidade/)).closest('form')!)
  await waitFor(() => expect(gravados).toHaveLength(1))
  expect(gravados[0]).toMatchObject({ quantidade: 1500, valorUnitario: 2350 })
})
