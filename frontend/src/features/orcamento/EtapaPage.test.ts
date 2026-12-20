import { fireEvent, screen, waitFor } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar, usuarioTeste } from '../../test/renderizar'
import EtapaPage from './EtapaPage.vue'

const ref = (id: number, codigo: string, descricao = `DESC ${codigo}`) => ({ id, codigo, descricao })
const linha = (natureza: ReturnType<typeof ref>, pos: number | null, ploa: number | null, loa: number | null) => ({
  propostaId: pos === null && ploa === null ? null : 5,
  unidadeGestora: ref(1, '420101', 'Defensoria Geral'),
  programaTrabalho: '03.092.4800.5600',
  funcao: ref(1, '03'),
  subfuncao: ref(2, '092'),
  programa: ref(3, '4800'),
  acao: ref(4, '5600', 'Assistência jurídica'),
  natureza,
  fonte: ref(1, '001.001.001', 'Tesouro'),
  pos,
  ploa,
  loa,
})
const comparacao = {
  exercicio: 2027,
  temLoa: true,
  situacaoLoa: 'PUBLICADA',
  linhas: [linha(ref(5, '3.1.90.11', 'VENCIMENTOS'), 1000000, null, 950000), linha(ref(6, '4.4.90.52', 'EQUIPAMENTOS'), null, null, 30000)],
  totalPos: 1000000,
  totalPloa: 0,
  totalLoa: 980000,
}

function api() {
  return vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
    const u = String(url)
    if (u.endsWith('/usuario-atual')) return new Response(JSON.stringify(usuarioTeste('GESTOR', 'g')))
    if (u.endsWith('/loas')) return new Response(JSON.stringify([{ exercicio: 2027, situacao: 'PUBLICADA' }]))
    if (init?.method === 'PUT') return new Response(null, { status: 204 })
    if (u.endsWith('/propostas-orcamentarias/2027')) return new Response(JSON.stringify(comparacao))
    return new Response('[]')
  })
}

describe('EtapaPage', () => {
  afterEach(() => vi.restoreAllMocks())

  it('POS: lista as dotações e mostra o total só da POS', async () => {
    api()
    await renderizar(EtapaPage, { props: { etapa: 'pos' } })
    expect(await screen.findByRole('heading', { name: 'POS · Proposta Orçamentária Setorial' })).toBeInTheDocument()
    expect(await screen.findByText('R$ 1.000.000,00')).toBeInTheDocument()
    expect(screen.getByText('1 de 2 dotações com valor')).toBeInTheDocument()
    expect(screen.getByText('VENCIMENTOS')).toBeInTheDocument()
    expect(screen.getByText('EQUIPAMENTOS')).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('switch', { name: 'Mostrar só dotações com POS' }))
    expect(screen.queryByText('EQUIPAMENTOS')).not.toBeInTheDocument()
  })

  it('PLOA: informa só a PLOA de uma dotação, sem mexer na POS', async () => {
    const fetch = api()
    await renderizar(EtapaPage, { props: { etapa: 'ploa' } })
    await fireEvent.click(await screen.findByText('VENCIMENTOS'))
    expect(await screen.findByLabelText('PLOA (R$)')).toHaveValue('')
    expect(screen.queryByLabelText('POS (R$)')).not.toBeInTheDocument()
    expect(screen.getByText('R$ 1.000.000,00', { selector: 'dd' })).toBeInTheDocument() // POS como referência
    await fireEvent.update(screen.getByLabelText('PLOA (R$)'), '900.000,00')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))
    await waitFor(() => {
      const put = fetch.mock.calls.find(([, i]) => i?.method === 'PUT')
      expect(String(put?.[0])).toBe('/api/v1/propostas-orcamentarias/2027/ploa')
      expect(JSON.parse(String(put![1]!.body))).toEqual({
        unidadeGestoraId: 1, funcaoId: 1, subfuncaoId: 2, programaId: 3, acaoId: 4, naturezaId: 5, fonteId: 1, valor: 900000,
      })
    })
    expect(await screen.findByText(/PLOA de 03.092.4800.5600 · 3.1.90.11 salva\./)).toBeInTheDocument()
  })

  it('PLOA: exige um valor (0 se não houver)', async () => {
    api()
    await renderizar(EtapaPage, { props: { etapa: 'ploa' } })
    await fireEvent.click(await screen.findByText('EQUIPAMENTOS'))
    await fireEvent.click(await screen.findByRole('button', { name: 'Salvar' }))
    expect(await screen.findByText('Informe o valor da PLOA (0 se não houver)')).toBeInTheDocument()
  })
})
