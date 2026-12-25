import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar, respostaAdministrador, usuarioTeste } from '../../test/renderizar'
import PrevisoesPage from './PrevisoesPage.vue'

const ref = (id: number, codigo: string) => ({ id, codigo, descricao: `DESC ${codigo}` })
const previsao = {
  id: 5,
  unidadeGestora: ref(2, '420030'),
  exercicio: 2026,
  natureza: ref(2, '1321.00.11'),
  fonte: ref(1, '001.001.001'),
  valorInicial: 100000,
  atoLoa: 'Lei 18.000/2025',
  valorAtual: 120000,
  quantidadeRevisoes: 1,
  mesesIniciais: Array(12).fill(10000),
  mesesAtuais: Array(12).fill(10000),
  criadoEm: '2026-01-05T10:00:00Z',
  criadoPor: 'gestor',
}
const revisao = {
  id: 9,
  numero: 1,
  dataRevisao: '2026-04-15',
  valorAnterior: 100000,
  valorRevisado: 120000,
  diferenca: 20000,
  meses: Array(12).fill(10000),
  ato: 'Decreto 1/2026',
  justificativa: 'Reestimativa',
  criadoEm: '2026-04-15T10:00:00Z',
  criadoPor: 'gestor',
}

describe('PrevisoesPage', () => {
  afterEach(() => vi.restoreAllMocks())

  it('lista as previsões, mostra o histórico e registra uma revisão sem apagar as anteriores', async () => {
    const fetch = vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
      const u = String(url)
      const admin = respostaAdministrador(url)
      if (admin) return admin
      if (u.startsWith('/api/v1/previsoes-receita?')) {
        return new Response(JSON.stringify({ itens: [previsao], totalInicial: 100000, totalAtual: 120000 }))
      }
      if (u === '/api/v1/previsoes-receita/5/revisoes' && init?.method === 'POST') {
        return new Response(JSON.stringify({ previsao, revisoes: [revisao] }), { status: 201 })
      }
      if (u === '/api/v1/previsoes-receita/5') {
        return new Response(JSON.stringify({ previsao, revisoes: [revisao] }))
      }
      return new Response('[]')
    })
    await renderizar(PrevisoesPage, { rota: '/previsoes' })

    expect(await screen.findByText('1321.00.11')).toBeInTheDocument()
    expect(screen.getByText('1 previsão(ões) em ' + new Date().getFullYear())).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('button', { name: /Histórico e revisões/ }))
    const dialogo = await screen.findByRole('dialog', { name: 'Histórico da previsão' })
    expect(await within(dialogo).findByText('Previsão inicial (LOA)')).toBeInTheDocument()
    expect(within(dialogo).getByText('1ª revisão')).toBeInTheDocument()
    expect(within(dialogo).getByText('Reestimativa')).toBeInTheDocument()

    await fireEvent.click(within(dialogo).getByRole('button', { name: /Registrar revisão/ }))
    // a revisão começa com os valores atuais de cada mês
    expect(within(dialogo).getByLabelText('Valor de Março')).toHaveValue('10.000,00')
    await fireEvent.click(within(dialogo).getByRole('button', { name: 'Salvar revisão' }))
    expect(await within(dialogo).findByText('Informe a justificativa')).toBeInTheDocument()

    await fireEvent.update(within(dialogo).getByLabelText(/Data da revisão/), '2026-08-20')
    await fireEvent.update(within(dialogo).getByLabelText('Valor de Dezembro'), '5.000,00')
    await fireEvent.update(within(dialogo).getByLabelText(/Justificativa/), 'Queda dos juros')
    await fireEvent.click(within(dialogo).getByRole('button', { name: 'Salvar revisão' }))

    await waitFor(() => {
      const envio = fetch.mock.calls.find(([url]) => String(url) === '/api/v1/previsoes-receita/5/revisoes')
      expect(JSON.parse(String(envio?.[1]?.body))).toEqual({
        dataRevisao: '2026-08-20',
        valoresMensais: [...Array(11).fill(10000), 5000],
        ato: null,
        justificativa: 'Queda dos juros',
      })
    })
    expect(await within(dialogo).findByText('Revisão registrada.')).toBeInTheDocument()
  })

  it('só o Administrador Geral vê e usa Excluir previsão', async () => {
    let geral = false
    const fetch = vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
      const u = String(url)
      if (u.endsWith('/usuario-atual')) return new Response(JSON.stringify(usuarioTeste('ADMINISTRADOR', 'a', { administradorGeral: geral })))
      if (u.startsWith('/api/v1/previsoes-receita?')) {
        return new Response(JSON.stringify({ itens: [previsao], totalInicial: 100000, totalAtual: 120000 }))
      }
      if (u === '/api/v1/previsoes-receita/5') {
        return init?.method === 'DELETE' ? new Response(null, { status: 204 }) : new Response(JSON.stringify({ previsao, revisoes: [revisao] }))
      }
      return new Response('[]')
    })
    const comum = await renderizar(PrevisoesPage, { rota: '/previsoes' })
    await fireEvent.click(await screen.findByRole('button', { name: /Histórico e revisões/ }))
    expect(await screen.findByRole('button', { name: /Registrar revisão/ })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Excluir previsão/ })).not.toBeInTheDocument()
    comum.unmount()

    geral = true
    await renderizar(PrevisoesPage, { rota: '/previsoes' })
    await fireEvent.click(await screen.findByRole('button', { name: /Histórico e revisões/ }))
    await fireEvent.click(await screen.findByRole('button', { name: /Excluir previsão/ }))
    await waitFor(() => expect(fetch.mock.calls.some(([, i]) => i?.method === 'DELETE')).toBe(true))
  })
})
