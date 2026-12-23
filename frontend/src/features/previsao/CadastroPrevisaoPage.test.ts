import { fireEvent, screen, waitFor } from '@testing-library/vue'
import userEvent from '@testing-library/user-event'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar, respostaAdministrador } from '../../test/renderizar'
import CadastroPrevisaoPage from './CadastroPrevisaoPage.vue'

const ref = (id: number, codigo: string) => ({ id, codigo, descricao: `DESC ${codigo}` })
const previsao = {
  id: 5,
  unidadeGestora: ref(2, '420030'),
  exercicio: new Date().getFullYear(),
  natureza: ref(2, '1321.00.11'),
  fonte: ref(1, '001.001.001'),
  valorInicial: 100000,
  atoLoa: 'Lei 18.000',
  valorAtual: 100000,
  quantidadeRevisoes: 0,
  mesesIniciais: [0, ...Array(11).fill(100000 / 11)],
  mesesAtuais: [0, ...Array(11).fill(100000 / 11)],
  criadoEm: '2026-01-05T10:00:00Z',
  criadoPor: 'gestor',
}

async function escolher(rotulo: RegExp, texto: string) {
  const campo = screen.getByLabelText(rotulo)
  await userEvent.click(campo)
  await userEvent.type(campo, texto)
  await userEvent.click(await screen.findByRole('option', { name: new RegExp(texto) }))
}

describe('CadastroPrevisaoPage', () => {
  afterEach(() => vi.restoreAllMocks())

  it('cadastra a LOA e em seguida passa a mostrar o histórico para registrar revisões', async () => {
    let salvo = false
    const fetch = vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
      const admin = respostaAdministrador(url)
      if (admin) return admin
      const u = String(url)
      if (u === '/api/v1/unidades-gestoras?modulo=receita') return new Response(JSON.stringify([{ id: 2, codigo: '420030', nome: 'FAJ' }]))
      if (u === '/api/v1/naturezas-receita') return new Response(JSON.stringify([ref(2, '1321.00.11')]))
      if (u === '/api/v1/fontes-recurso') return new Response(JSON.stringify([ref(1, '001.001.001')]))
      if (u === '/api/v1/previsoes-receita' && init?.method === 'POST') {
        salvo = true
        return new Response(JSON.stringify(previsao), { status: 201 })
      }
      if (u.startsWith('/api/v1/previsoes-receita?')) {
        const itens = salvo ? [previsao] : []
        return new Response(JSON.stringify({ itens, totalInicial: 0, totalAtual: 0 }))
      }
      if (u.startsWith('/api/v1/meses-receita?')) {
        return new Response(
          JSON.stringify(
            Array.from({ length: 12 }, (_, i) => ({ mes: i + 1, fechado: i === 0, alteradoPor: null, alteradoEm: null })),
          ),
        )
      }
      if (u === '/api/v1/previsoes-receita/5') return new Response(JSON.stringify({ previsao, revisoes: [] }))
      return new Response('[]')
    })
    await renderizar(CadastroPrevisaoPage, { rota: '/previsoes/cadastro' })

    expect(screen.getByText(/Preencha os quatro campos/)).toBeInTheDocument()
    await escolher(/Unidade Gestora/, '420030')
    await escolher(/Natureza de receita/, '1321.00.11')
    await escolher(/Fonte de recurso/, '001.001.001')

    expect(await screen.findByText('2. Previsão inicial (LOA)')).toBeInTheDocument()
    // janeiro está fechado: o campo fica travado e a divisão usa só os 11 meses abertos
    expect(await screen.findByLabelText('Valor de Janeiro')).toBeDisabled()
    await fireEvent.update(screen.getByLabelText('Total do ano'), '110.000,00')
    await fireEvent.click(screen.getByRole('button', { name: /Dividir igualmente/ }))
    expect(screen.getByLabelText('Valor de Fevereiro')).toHaveValue('10.000,00')
    await fireEvent.update(screen.getByLabelText('Valor de Dezembro'), '20.000,00')
    await fireEvent.click(screen.getByRole('button', { name: /Salvar LOA/ }))

    await waitFor(() => {
      const envio = fetch.mock.calls.find(([url, init]) => String(url) === '/api/v1/previsoes-receita' && init?.method === 'POST')
      expect(JSON.parse(String(envio?.[1]?.body))).toMatchObject({
        unidadeGestoraId: 2,
        naturezaId: 2,
        fonteId: 1,
        valoresMensais: [0, ...Array(10).fill(10000), 20000],
      })
    })
    expect(await screen.findByText('2. LOA e revisões')).toBeInTheDocument()
    expect(await screen.findByText('Previsão inicial (LOA)')).toBeInTheDocument()
    expect(await screen.findByRole('button', { name: /Registrar revisão/ })).toBeInTheDocument()
  })
})
