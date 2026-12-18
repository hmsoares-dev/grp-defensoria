import { fireEvent, screen, waitFor } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar } from '../../test/renderizar'
import AbaExecucao from '../contratos/AbaExecucao.vue'
import DespesasPage from './DespesasPage.vue'
import { origemDaDespesa, parametros, filtrosVazios, type Despesa } from './despesas'

const despesa = {
  id: 521,
  unidadeGestora: { id: 1, codigo: '420101', nome: 'DEFENSORIA GERAL' },
  processoAdministrativo: '0000001348/2014',
  processoPagamento: null,
  fornecedores: [{ id: 1, documento: '11222333000181', nome: 'Acx Engenharia Ltda' }],
  classificacao: { id: 6, descricao: 'Serviços em Geral' },
  situacao: 'EM_EXECUCAO',
  objeto: 'Fechamento do reservatório de água',
  justificativa: null,
  empenhado: 6614.57,
  centrosCusto: [{ id: 9, descricao: 'Rua Boa Vista - 200' }],
  criadoEm: '2026-12-18T02:00:00Z',
  criadoPor: 'maria',
  alteradoEm: '2026-12-18T02:00:00Z',
  alteradoPor: 'maria',
}

describe('Despesa sem contrato', () => {
  afterEach(() => vi.restoreAllMocks())

  it('monta os filtros da pesquisa', () => {
    expect(parametros(filtrosVazios())).toBe('?situacao=EM_EXECUCAO')
    expect(parametros({ ...filtrosVazios(), situacao: [], processo: ' 1348 ', classificacaoId: 6 })).toBe(
      '?processo=1348&classificacaoId=6',
    )
  })

  it('lista as despesas e pesquisa pelos filtros', async () => {
    const urls: string[] = []
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) => {
      const u = String(url)
      urls.push(u)
      if (u.startsWith('/api/v1/despesas-sem-contrato')) return new Response(JSON.stringify([despesa]))
      return new Response('[]')
    })
    await renderizar(DespesasPage)

    expect(await screen.findByText('0000001348/2014')).toBeInTheDocument()
    expect(screen.getByText('Acx Engenharia Ltda')).toBeInTheDocument()
    expect(screen.getByText('Serviços em Geral')).toBeInTheDocument()
    expect(screen.getByText(/6\.614,57/)).toBeInTheDocument()
    expect(urls.some((u) => u.includes('situacao=EM_EXECUCAO'))).toBe(true)

    await fireEvent.update(screen.getByLabelText('Número do processo administrativo'), '1348')
    await fireEvent.click(screen.getByRole('button', { name: /Pesquisar/ }))
    await waitFor(() => expect(urls.some((u) => u.includes('processo=1348'))).toBe(true))
  })

  it('execução da despesa não tem teto nem saldo a empenhar e usa as rotas da despesa', async () => {
    const urls: string[] = []
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) => {
      const u = String(url)
      urls.push(u)
      if (u.includes('/execucao'))
        return new Response(
          JSON.stringify({
            resumo: { valorAtual: null, empenhado: 6614.57, liquidado: 0, programado: 0, pago: 0, saldoAEmpenhar: null, aLiquidar: 6614.57, aPagar: 0 },
            empenhos: [],
            notas: [],
            programacoes: [],
            pagamentos: [],
          }),
        )
      if (u.includes('usuario-atual')) return new Response(JSON.stringify({ login: 'op', perfis: ['OPERADOR'], modulos: [] }))
      return new Response('[]')
    })
    await renderizar(AbaExecucao, { props: { origem: origemDaDespesa(despesa as Despesa) } })

    expect(await screen.findByText('Empenhado a liquidar')).toBeInTheDocument()
    expect(screen.queryByText('Saldo a empenhar')).not.toBeInTheDocument()
    expect(screen.queryByText('Valor atualizado')).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: /Incluir empenho/ })).toBeInTheDocument()
    expect(urls).toContain('/api/v1/despesas-sem-contrato/521/execucao')
  })
})
