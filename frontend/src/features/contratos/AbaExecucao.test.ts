import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar, usuarioTeste } from '../../test/renderizar'
import AbaExecucao from './AbaExecucao.vue'
import { lerNumeroOuNulo, totalMeses } from './execucao'

const contrato = {
  id: 9,
  situacao: 'EM_EXECUCAO',
  unidadeGestora: { id: 1, codigo: '420101', nome: 'Defensoria Geral' },
  processoAdministrativo: '2024/0001012',
  fornecedores: [{ id: 3, documento: '11222333000181', nome: 'Agência Ltda' }],
}

const empenho = {
  id: 7, unidadeGestora: contrato.unidadeGestora, ano: 2026, numero: '00012', numeroFormatado: '2026NE00012',
  dataEmissao: '2026-01-10',
  dotacao: { id: 40, programaTrabalho: '03.092.4800.5678', acao: 'Estágio', natureza: '3.3.90.39', naturezaDescricao: 'Serviços', fonte: '001.001.001', fonteDescricao: 'Tesouro', valor: 100000, empenhado: 60000, saldo: 40000 },
  dotacaoExcedida: false, fornecedorId: 3, fornecedor: 'Agência Ltda', processo: null, notaReserva: null, valor: 60000,
  meses: { '1': 5000, '2': 5000 }, liquidadoPorMes: { '1': 5000 }, liquidado: 5000, pago: 4000, observacao: null,
  alteradoEm: '2026-12-18T10:00:00Z', alteradoPor: 'operador',
}

const execucao = {
  resumo: { valorAtual: 100000, empenhado: 60000, liquidado: 5000, programado: 4000, pago: 4000, saldoAEmpenhar: 40000, aLiquidar: 55000, aPagar: 1000 },
  empenhos: [empenho],
  notas: [{ id: 11, empenhoId: 7, empenho: '2026NE00012', ano: 2026, numero: '00034', numeroFormatado: '2026NL00034', data: '2026-02-05', mesReferencia: 1, valor: 5000, programado: 4000, observacao: null, alteradoEm: '2026-12-18T10:00:00Z', alteradoPor: 'operador' }],
  programacoes: [{ id: 21, notaLancamentoId: 11, notaLancamento: '2026NL00034', empenho: '2026NE00012', ano: 2026, numero: '00056', numeroFormatado: '2026PD00056', data: '2026-02-06', valor: 4000, pago: 4000, observacao: null, alteradoEm: '2026-12-18T10:00:00Z', alteradoPor: 'operador' }],
  pagamentos: [],
  faturas: [],
}

describe('AbaExecucao', () => {
  afterEach(() => vi.restoreAllMocks())

  it('lê valores e soma a programação', () => {
    expect(lerNumeroOuNulo('1.234,56')).toBe(1234.56)
    expect(lerNumeroOuNulo('')).toBeNull()
    expect(lerNumeroOuNulo('12,345')).toBeNaN()
    expect(totalMeses({ '1': 0.1, '2': 0.2, '3': null })).toBe(0.3)
  })

  it('mostra o resumo e inclui empenho com a programação mensal', async () => {
    const posts: unknown[] = []
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
      const u = String(url)
      if (init?.method === 'POST') {
        posts.push({ url: u, corpo: JSON.parse(String(init.body)) })
        return new Response(JSON.stringify({ id: 99 }), { status: 201 })
      }
      if (u.includes('/execucao')) return new Response(JSON.stringify(execucao))
      if (u.includes('/dotacoes')) return new Response(JSON.stringify([empenho.dotacao]))
      if (u.includes('unidades-gestoras')) return new Response(JSON.stringify([contrato.unidadeGestora]))
      if (u.includes('usuario-atual')) return new Response(JSON.stringify(usuarioTeste('OPERADOR', 'op')))
      return new Response('[]')
    })
    await renderizar(AbaExecucao, { props: { contrato } })

    expect(await screen.findByText('2026NE00012')).toBeInTheDocument()
    expect(screen.getByText('Saldo a empenhar').nextElementSibling).toHaveTextContent('40.000,00')

    await fireEvent.click(screen.getByRole('button', { name: /Incluir empenho/ }))
    const dialogo = await screen.findByRole('dialog', { name: /Incluir empenho/ })
    await fireEvent.update(within(dialogo).getByLabelText('Número do empenho *'), '00020')
    await fireEvent.update(within(dialogo).getByLabelText('Emissão *'), `${new Date().getFullYear()}-03-01`)
    const dot = within(dialogo).getByLabelText(/Dotação da LOA/) as HTMLInputElement
    dot.focus()
    await fireEvent.focus(dot)
    await fireEvent.update(dot, '03.092')
    await fireEvent.click(await screen.findByRole('option', { name: /03\.092\.4800\.5678/ }))
    await waitFor(() => expect(screen.queryByRole('listbox')).not.toBeInTheDocument())

    await fireEvent.update(within(dialogo).getByLabelText('Março'), '15.000,00')
    await fireEvent.click(within(dialogo).getByRole('button', { name: /Repetir o 1º valor/ }))
    expect(within(dialogo).getByLabelText('Dezembro')).toHaveValue('15.000,00')
    expect(await within(dialogo).findByText('R$ 150.000,00')).toBeInTheDocument()
    expect(within(dialogo).getByText(/Passa do saldo a empenhar do contrato/)).toBeInTheDocument()
    expect(within(dialogo).getByText(/Passa do saldo da dotação/)).toBeInTheDocument()

    await fireEvent.click(within(dialogo).getByRole('button', { name: 'Salvar' }))
    await waitFor(() => expect(posts).toHaveLength(1))
    expect(posts[0]).toMatchObject({
      url: '/api/v1/contratos/9/empenhos',
      corpo: { unidadeGestoraId: 1, numero: '00020', dotacaoId: 40, fornecedorId: 3, meses: { '3': 15000, '12': 15000 } },
    })
  })

  it('paga só fatura atestada, com o documento e o valor liberado pelo ateste', async () => {
    const fatura = {
      atesteId: 31, atestada: true, competencia: '2026-01-01', tipoDocumento: 'NOTA_FISCAL', numeroDocumento: 'NF 88',
      dataEmissao: '2026-02-01', dataAteste: '2026-02-04', valorDocumento: 4000, valorAPagar: 3800, pago: 0, saldo: 3800,
    }
    const posts: unknown[] = []
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
      const u = String(url)
      if (init?.method === 'POST') {
        posts.push({ url: u, corpo: JSON.parse(String(init.body)) })
        return new Response(JSON.stringify({ id: 99 }), { status: 201 })
      }
      if (u.includes('/execucao')) {
        return new Response(JSON.stringify({ ...execucao, faturas: [fatura, { ...fatura, atesteId: 32, atestada: false, numeroDocumento: 'NF 89' }] }))
      }
      if (u.includes('usuario-atual')) return new Response(JSON.stringify(usuarioTeste('OPERADOR', 'op')))
      return new Response('[]')
    })
    await renderizar(AbaExecucao, { props: { contrato } })
    await fireEvent.click(await screen.findByRole('tab', { name: /Pagamentos/ }))
    expect(await screen.findByText(/Uma fatura ainda aguarda/)).toHaveTextContent('NF 89')

    await fireEvent.click(screen.getByRole('button', { name: /Incluir pagamento/ }))
    const dialogo = await screen.findByRole('dialog', { name: /Incluir pagamento/ })
    const escolher = async (rotulo: RegExp, texto: string, opcao: RegExp) => {
      const campo = within(dialogo).getByLabelText(rotulo) as HTMLInputElement
      campo.focus()
      await fireEvent.focus(campo)
      await fireEvent.update(campo, texto)
      await fireEvent.click(await screen.findByRole('option', { name: opcao }))
      await waitFor(() => expect(screen.queryByRole('listbox')).not.toBeInTheDocument())
    }
    await escolher(/Programação de desembolso/, '2026PD', /2026PD00056/)
    await fireEvent.click(within(dialogo).getByRole('button', { name: 'Salvar' }))
    expect(await within(dialogo).findByText('Escolha a fatura atestada')).toBeInTheDocument()

    await escolher(/Fatura atestada/, 'NF 8', /NF 88/)
    expect(within(dialogo).getByLabelText(/Valor do documento/)).toHaveValue('4.000,00')
    expect(within(dialogo).getByLabelText(/Desconto/)).toHaveValue('200,00')
    await fireEvent.update(within(dialogo).getByLabelText(/Desconto/), '100,00')
    await fireEvent.update(within(dialogo).getByLabelText('Pagamento *'), '2026-02-03')
    await fireEvent.click(within(dialogo).getByRole('button', { name: 'Salvar' }))
    expect(await within(dialogo).findByText(/O ateste libera/)).toBeInTheDocument()
    expect(within(dialogo).getByText('Ateste em 04/02/2026')).toBeInTheDocument()
    expect(posts).toHaveLength(0)

    await fireEvent.update(within(dialogo).getByLabelText(/Desconto/), '200,00')
    await fireEvent.update(within(dialogo).getByLabelText('Pagamento *'), '2026-02-10')
    await fireEvent.click(within(dialogo).getByRole('button', { name: 'Salvar' }))
    await waitFor(() => expect(posts).toHaveLength(1))
    expect(posts[0]).toMatchObject({
      url: '/api/v1/programacoes-desembolso/21/pagamentos',
      corpo: { atesteId: 31, tipoDocumento: 'NOTA_FISCAL', numeroDocumento: 'NF 88', valorDocumento: 4000, desconto: 200 },
    })
  })
})
