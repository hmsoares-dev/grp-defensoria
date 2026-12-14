import { fireEvent, screen, waitFor } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar } from '../../test/renderizar'
import ReceitasPage from './ReceitasPage.vue'

const ref = (id: number, codigo: string) => ({ id, codigo, descricao: `DESC ${codigo}` })
const receita = {
  id: 7,
  unidadeGestora: ref(1, '420101'),
  exercicio: 2026,
  competencia: 11,
  dataCredito: '2026-11-10',
  natureza: ref(1, '1122.01.11'),
  fonte: ref(2, '002.001.055'),
  valor: 1234.56,
  tipoDocumento: 'PIX',
  numeroDocumento: 'D1',
  historico: null,
  origem: 'MANUAL',
  situacao: 'REGISTRADA',
  estornadoEm: null,
  estornadoPor: null,
  motivoEstorno: null,
  criadoEm: '2026-11-10T10:00:00',
  criadoPor: 'teste',
}

describe('ReceitasPage', () => {
  afterEach(() => vi.restoreAllMocks())

  it('lista as receitas e estorna com motivo', async () => {
    const fetch = vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
      const u = String(url)
      if (u.startsWith('/api/v1/arrecadacoes?')) {
        return new Response(JSON.stringify({ itens: [receita], total: 1, pagina: 0, tamanho: 20, totalValor: 1234.56 }))
      }
      if (u === '/api/v1/arrecadacoes/7/estorno' && init?.method === 'POST') {
        return new Response(JSON.stringify({ ...receita, situacao: 'ESTORNADA' }))
      }
      return new Response('[]')
    })
    await renderizar(ReceitasPage, { props: { salvo: true }, rota: '/receitas' })

    expect(screen.getByText('Receita salva.')).toBeInTheDocument()
    expect(await screen.findByText('10/11/2026')).toBeInTheDocument()
    expect(screen.getByText('PIX D1')).toBeInTheDocument()
    expect(screen.getByText('1 receita(s) encontrada(s)')).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('button', { name: /Estornar/ }))
    const confirmar = await screen.findByRole('button', { name: 'Confirmar estorno' })
    expect(confirmar).toBeDisabled()
    await fireEvent.update(screen.getByLabelText(/Motivo do estorno/), 'Lançado em duplicidade')
    await fireEvent.click(confirmar)

    await waitFor(() => {
      const envio = fetch.mock.calls.find(([url]) => String(url) === '/api/v1/arrecadacoes/7/estorno')
      expect(JSON.parse(String(envio?.[1]?.body))).toEqual({ motivo: 'Lançado em duplicidade' })
    })
  })
})
