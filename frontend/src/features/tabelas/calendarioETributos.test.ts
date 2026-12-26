import { fireEvent, screen, waitFor } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar } from '../../test/renderizar'
import { hojeIso } from '../receita/formato'
import DiasSemExpedientePage from './DiasSemExpedientePage.vue'
import RetencaoImpostosPage from './RetencaoImpostosPage.vue'

const base = { inicio: '2000-01-01', fim: null, motivo: 'Feriado nacional.', motivoFim: null, registradoPor: 'migracao', dia: null, mes: null, diasDaPascoa: null }
const dias = [
  { ...base, id: 1, nome: 'Independência do Brasil', tipo: 'TODO_ANO', dia: 7, mes: 9 },
  { ...base, id: 2, nome: 'Carnaval (terça-feira)', tipo: 'PASCOA', diasDaPascoa: -47 },
  { ...base, id: 3, nome: 'Ponto facultativo', tipo: 'DATA_UNICA', inicio: '2099-12-24', fim: '2099-12-24' },
]
const tributo = {
  id: 5, nome: 'IRRF', descricao: 'Limpeza, vigilância.',
  vigencias: [{ id: 9, inicio: '2000-01-01', fim: null, motivo: 'Inicial', registradoPor: 'migracao' }],
}

function simular(corpo: unknown) {
  return vi.spyOn(globalThis, 'fetch').mockImplementation(async (_u, init) =>
    init?.method === 'POST' ? new Response('{"id":1}', { status: 201 }) : new Response(JSON.stringify(corpo)))
}
const enviado = (f: ReturnType<typeof simular>) => {
  const c = f.mock.calls.find(([, init]) => init?.method === 'POST')
  return c && { url: String(c[0]), corpo: JSON.parse(String(c[1]?.body)) }
}

describe('Calendário e impostos em Tabelas', () => {
  afterEach(() => vi.restoreAllMocks())

  it('mostra quando cada dia cai e inclui um ponto facultativo', async () => {
    const fetch = simular({ podeAlterar: true, dias })
    await renderizar(DiasSemExpedientePage)
    expect(await screen.findByText('7 de setembro, todo ano')).toBeInTheDocument()
    expect(screen.getByText('47 dias antes da Páscoa')).toBeInTheDocument()
    expect(screen.getByText('24/12/2099, só neste dia')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Excluir Ponto facultativo' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Excluir Independência do Brasil' })).not.toBeInTheDocument()

    await fireEvent.click(screen.getByRole('button', { name: 'Incluir dia' }))
    await fireEvent.update(await screen.findByLabelText('Nome *'), 'Véspera')
    await fireEvent.update(screen.getByLabelText('Data *'), '2099-12-31')
    await fireEvent.update(screen.getByLabelText(/Motivo ou norma/), 'Ato 1')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))
    await waitFor(() => expect(enviado(fetch)?.corpo).toMatchObject({ nome: 'Véspera', tipo: 'DATA_UNICA', data: '2099-12-31', inicio: null }))
  })

  it('encerra e volta a usar um imposto, sem percentual; quem não é administrador só consulta', async () => {
    let fetch = simular({ podeAlterar: true, tributos: [tributo] })
    let tela = await renderizar(RetencaoImpostosPage)
    await fireEvent.click(await screen.findByRole('button', { name: 'Encerrar: IRRF' }))
    expect(screen.queryByRole('button', { name: /Voltar a usar/ })).not.toBeInTheDocument()
    await fireEvent.click(await screen.findByRole('button', { name: 'Salvar' }))
    await waitFor(() => expect(enviado(fetch)).toEqual({ url: '/api/v1/tributos-retencao/5/fim', corpo: { aPartirDe: hojeIso() } }))
    tela.unmount()
    vi.restoreAllMocks()

    const encerrado = { ...tributo, vigencias: [{ ...tributo.vigencias[0], fim: '2020-01-01' }] }
    fetch = simular({ podeAlterar: true, tributos: [encerrado] })
    tela = await renderizar(RetencaoImpostosPage)
    expect(await screen.findByText('Fora de uso')).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: 'Voltar a usar: IRRF' }))
    expect(screen.queryByLabelText(/Alíquota/)).not.toBeInTheDocument()
    await fireEvent.click(await screen.findByRole('button', { name: 'Salvar' }))
    expect(await screen.findByText('Informe o motivo ou a norma.')).toBeInTheDocument()
    await fireEvent.update(screen.getByLabelText(/Motivo ou norma/), 'Nova norma')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))
    await waitFor(() => expect(enviado(fetch)).toEqual({
      url: '/api/v1/tributos-retencao/5/vigencias', corpo: { inicio: hojeIso(), motivo: 'Nova norma' },
    }))
    tela.unmount()
    vi.restoreAllMocks()
    simular({ podeAlterar: false, tributos: [tributo] })
    await renderizar(RetencaoImpostosPage)
    expect(await screen.findByText('Em uso')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Encerrar/ })).not.toBeInTheDocument()
  })
})
