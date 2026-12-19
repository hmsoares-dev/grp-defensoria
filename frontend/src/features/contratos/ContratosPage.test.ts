import { fireEvent, screen, waitFor } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar } from '../../test/renderizar'
import ContratosPage from './ContratosPage.vue'

const contrato = {
  id: 5048,
  unidadeGestora: { id: 1, codigo: '420101', nome: 'DEFENSORIA GERAL' },
  numeroFormatado: '0000000012/2024',
  numero: 12,
  ano: 2024,
  processoAdministrativo: '2024/0003779',
  fornecedores: [{ id: 1, documento: '11222333000181', nome: 'Centro de Integração Empresa Escola - CIEE' }],
  classificacao: { id: 6, descricao: 'Estagiários em geral' },
  situacao: 'EM_EXECUCAO',
  objeto: 'Programas de estágio',
  valorOriginal: 1500000,
  valorAtual: 1500000,
  dataInicioVigencia: '2024-07-01',
  dataFinal: '2026-12-31',
  dataFinalAtual: '2026-12-31',
  diasParaVencimento: 13,
  alerta: 'ATE_30_DIAS',
  centrosCusto: [{ id: 9, descricao: 'CTI' }],
  alteradoEm: '2026-12-18T02:00:00Z',
  alteradoPor: 'maria',
}

describe('ContratosPage', () => {
  afterEach(() => vi.restoreAllMocks())

  it('lista os contratos com o aviso de vencimento e pesquisa pelos filtros', async () => {
    const urls: string[] = []
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) => {
      const u = String(url)
      urls.push(u)
      if (u.startsWith('/api/v1/contratos')) return new Response(JSON.stringify([contrato]))
      return new Response('[]')
    })
    await renderizar(ContratosPage)

    expect(await screen.findByText('0000000012/2024')).toBeInTheDocument()
    expect(screen.getByText('Centro de Integração Empresa Escola - CIEE')).toBeInTheDocument()
    expect(screen.getByText('11.222.333/0001-81')).toBeInTheDocument()
    expect(screen.getByText(/Vence em 13 dias/)).toBeInTheDocument()
    expect(screen.getByText('Vence de 31 a 75 dias')).toBeInTheDocument() // legenda
    // por padrão só os vigentes
    expect(urls.some((u) => u.includes('situacao=AGUARDANDO_ORDEM_SERVICO&situacao=EM_EXECUCAO'))).toBe(true)

    await fireEvent.update(screen.getByLabelText('Fornecedor (nome ou CNPJ/CPF)'), 'ciee')
    await fireEvent.click(screen.getByRole('button', { name: /Pesquisar/ }))
    await waitFor(() => expect(urls.some((u) => u.includes('fornecedor=ciee'))).toBe(true))
  })
})
