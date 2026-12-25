import { fireEvent, screen, waitFor } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar } from '../../test/renderizar'
import { hojeIso } from '../receita/formato'
import DiasSemExpedientePage from './DiasSemExpedientePage.vue'
import RetencaoImpostosPage from './RetencaoImpostosPage.vue'
import { lerAliquota } from './tributos'

const base = { inicio: '2000-01-01', fim: null, motivo: 'Feriado nacional.', motivoFim: null, registradoPor: 'migracao', dia: null, mes: null, diasDaPascoa: null }
const dias = [
  { ...base, id: 1, nome: 'Independência do Brasil', tipo: 'TODO_ANO', dia: 7, mes: 9 },
  { ...base, id: 2, nome: 'Carnaval (terça-feira)', tipo: 'PASCOA', diasDaPascoa: -47 },
  { ...base, id: 3, nome: 'Ponto facultativo', tipo: 'DATA_UNICA', inicio: '2099-12-24', fim: '2099-12-24' },
]
const tributo = {
  id: 5, nome: 'IRRF: demais serviços', descricao: 'Limpeza, vigilância.',
  vigencias: [{ id: 9, aliquota: 4.8, inicio: '2000-01-01', fim: null, motivo: 'Inicial', registradoPor: 'migracao' }],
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

  it('lê alíquotas com até 4 casas', () => {
    expect(lerAliquota('4,8')).toBe(4.8)
    expect(lerAliquota('0,6525%')).toBe(0.6525)
    expect(lerAliquota('101')).toBeNaN()
    expect(lerAliquota('')).toBeNaN()
  })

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

  it('muda a alíquota com data e motivo; quem não é administrador só consulta', async () => {
    const fetch = simular({ podeAlterar: true, tributos: [tributo] })
    const tela = await renderizar(RetencaoImpostosPage)
    await fireEvent.click(await screen.findByRole('button', { name: 'Mudar alíquota: IRRF: demais serviços' }))
    await fireEvent.update(await screen.findByLabelText('Alíquota *'), '5,25')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))
    expect(await screen.findByText('Informe o motivo ou a norma.')).toBeInTheDocument()
    await fireEvent.update(screen.getByLabelText(/Motivo ou norma/), 'Nova IN')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))
    await waitFor(() => expect(enviado(fetch)).toEqual({
      url: '/api/v1/tributos-retencao/5/vigencias', corpo: { aliquota: 5.25, inicio: hojeIso(), motivo: 'Nova IN' },
    }))
    tela.unmount()
    simular({ podeAlterar: false, tributos: [tributo] })
    await renderizar(RetencaoImpostosPage)
    expect((await screen.findAllByText('4,8%')).length).toBeGreaterThan(0)
    expect(screen.queryByRole('button', { name: /Mudar alíquota/ })).not.toBeInTheDocument()
  })
})
