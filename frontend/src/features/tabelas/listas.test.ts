import { fireEvent, screen, waitFor } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { defineComponent, h } from 'vue'
import { renderizar } from '../../test/renderizar'
import { hojeIso } from '../receita/formato'
import { useTiposDocumento } from './listas'
import ListasSistemaPage from './ListasSistemaPage.vue'

const periodo = { id: 1, inicio: '2000-01-01', fim: null as string | null, motivo: 'Lista inicial do GRP.', motivoFim: null, registradoPor: 'migracao' }
const listas = [
  {
    codigo: 'DOCUMENTO_PAGAMENTO', modulo: 'Contratos', nome: 'Tipos de documento de pagamento', descricao: 'Do ateste.', numerica: false,
    itens: [
      { codigo: 'FATURA', periodos: [{ ...periodo, id: 3, inicio: '2026-06-01', descricao: 'Fatura de serviço' }, { ...periodo, id: 2, fim: '2026-05-31', descricao: 'Fatura' }] },
      { codigo: 'RECIBO', periodos: [{ ...periodo, id: 4, fim: '2026-03-31', descricao: 'Recibo', motivoFim: 'Saiu.' }] },
    ],
  },
  {
    codigo: 'AUDESP_SITUACAO_OBRA', modulo: 'Obras', nome: 'Situações da obra', descricao: 'Do TCE-SP.', numerica: true,
    itens: [{ codigo: '10', periodos: [{ ...periodo, id: 5, descricao: 'Em execução' }] }],
  },
]

function simular(podeAlterar = true) {
  return vi.spyOn(globalThis, 'fetch').mockImplementation(async (_u, init) =>
    init?.method === 'POST' ? new Response('{"id":1}', { status: 201 }) : new Response(JSON.stringify({ podeAlterar, listas })))
}
const enviado = (f: ReturnType<typeof simular>) => {
  const c = f.mock.calls.find(([, init]) => init?.method === 'POST')
  return c && { url: String(c[0]), corpo: JSON.parse(String(c[1]?.body)) }
}

describe('Listas do sistema', () => {
  afterEach(() => vi.restoreAllMocks())

  it('mostra uso e histórico e encerra um item', async () => {
    const fetch = simular()
    await renderizar(ListasSistemaPage, { props: { lista: 'DOCUMENTO_PAGAMENTO' } })
    expect(await screen.findByText('Em uso desde 01/06/2026')).toBeInTheDocument()
    expect(screen.getByText('Fora de uso. Usado até 31/03/2026')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Voltar a usar: Recibo' })).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: 'Histórico: Fatura de serviço' }))
    expect(await screen.findByText('01/01/2000 a 31/05/2026')).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: 'Encerrar: Fatura de serviço' }))
    await fireEvent.click(await screen.findByRole('button', { name: 'Salvar' }))
    expect(await screen.findByText('Informe a data e o motivo.')).toBeInTheDocument()
    await fireEvent.update(screen.getByLabelText(/Motivo ou norma/), 'Norma 2')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))
    await waitFor(() => expect(enviado(fetch)).toEqual({
      url: '/api/v1/listas-sistema/DOCUMENTO_PAGAMENTO/itens/FATURA/fim', corpo: { aPartirDe: hojeIso(), motivo: 'Norma 2' },
    }))
  })

  it('lista do TCE-SP pede o código; quem não é administrador só consulta', async () => {
    simular()
    const tela = await renderizar(ListasSistemaPage, { props: { lista: 'AUDESP_SITUACAO_OBRA' } })
    await fireEvent.click(await screen.findByRole('button', { name: 'Incluir item' }))
    await fireEvent.click(await screen.findByRole('button', { name: 'Salvar' }))
    expect(await screen.findByText('Informe o código do TCE-SP.')).toBeInTheDocument()
    tela.unmount()
    vi.restoreAllMocks()
    simular(false)
    await renderizar(ListasSistemaPage, { props: { lista: 'AUDESP_SITUACAO_OBRA' } })
    expect(await screen.findByText('Em execução')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Incluir item' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Encerrar/ })).not.toBeInTheDocument()
  })

  it('documento antigo usa o nome e as opções da data dele', async () => {
    simular()
    const Tela = defineComponent(() => {
      const tipos = useTiposDocumento()
      return () => h('div', [
        h('p', `antes: ${tipos.nome('FATURA', '2026-02-01')}`),
        h('p', `hoje: ${tipos.opcoes(null).map((o) => o.label).join(', ')}`),
        h('p', `emissão: ${tipos.opcoes(null, '2026-02-01').map((o) => o.label).join(', ')}`),
        h('p', `gravado: ${tipos.opcoes('RECIBO').map((o) => o.value).join(', ')}`),
      ])
    })
    await renderizar(Tela)
    expect(await screen.findByText('antes: Fatura')).toBeInTheDocument()
    expect(screen.getByText('hoje: Fatura de serviço')).toBeInTheDocument()
    expect(screen.getByText('emissão: Fatura, Recibo')).toBeInTheDocument()
    expect(screen.getByText('gravado: FATURA, RECIBO')).toBeInTheDocument()
  })
})
