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
  alerta: 'FAIXA_1',
  centrosCusto: [{ id: 9, descricao: 'CTI' }],
  alteradoEm: '2026-12-18T02:00:00Z',
  alteradoPor: 'maria',
}

const regras = [45, 90, 90, 200].map((valor, i) => ({
  codigo: `CONTRATO_AVISO_VENCIMENTO_${i + 1}`,
  vigencias: [{ id: i, valor: String(valor), inicio: '2000-01-01', fim: null }],
}))

describe('ContratosPage', () => {
  afterEach(() => vi.restoreAllMocks())

  it('lista os contratos com o aviso de vencimento e pesquisa pelos filtros', async () => {
    const urls: string[] = []
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) => {
      const u = String(url)
      urls.push(u)
      if (u.startsWith('/api/v1/contratos')) return new Response(JSON.stringify([contrato]))
      if (u.startsWith('/api/v1/regras-sistema')) return new Response(JSON.stringify({ podeAlterar: false, regras }))
      return new Response('[]')
    })
    await renderizar(ContratosPage)

    expect(await screen.findByText('0000000012/2024')).toBeInTheDocument()
    expect(screen.getByText('Centro de Integração Empresa Escola - CIEE')).toBeInTheDocument()
    expect(screen.getByText('11.222.333/0001-81')).toBeInTheDocument()
    expect(screen.getByText(/Vence em 13 dias/)).toBeInTheDocument()
    // legenda com os dias das regras; faixa com o mesmo número da anterior não aparece
    expect(await screen.findByText('Vence em até 45 dias')).toBeInTheDocument()
    expect(screen.getByText('Vence de 46 a 90 dias')).toBeInTheDocument()
    expect(screen.getByText('Vence de 91 a 200 dias')).toBeInTheDocument()
    // por padrão só os vigentes
    expect(urls.some((u) => u.includes('situacao=AGUARDANDO_ORDEM_SERVICO&situacao=EM_EXECUCAO'))).toBe(true)

    await fireEvent.update(screen.getByLabelText('Fornecedor (nome ou CNPJ/CPF)'), 'ciee')
    await fireEvent.click(screen.getByRole('button', { name: /Pesquisar/ }))
    await waitFor(() => expect(urls.some((u) => u.includes('fornecedor=ciee'))).toBe(true))
  })
})
