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
  alteradoEm: '2026-12-18T10:00:00Z', alteradoPor: 'operador', movimentos: [] as unknown[],
}

const execucao = {
  resumo: { valorAtual: 100000, empenhado: 60000, liquidado: 5000, programado: 4000, pago: 4000, saldoAEmpenhar: 40000, aLiquidar: 55000, aPagar: 1000 },
  empenhos: [empenho],
  notas: [{ id: 11, empenhoId: 7, empenho: '2026NE00012', ano: 2026, numero: '00034', numeroFormatado: '2026NL00034', data: '2026-02-05', mesReferencia: 1, valor: 5000, programado: 4000, observacao: null, alteradoEm: '2026-12-18T10:00:00Z', alteradoPor: 'operador', movimentos: [] as unknown[] }],
  programacoes: [{ id: 21, notaLancamentoId: 11, notaLancamento: '2026NL00034', empenho: '2026NE00012', ano: 2026, numero: '00056', numeroFormatado: '2026PD00056', data: '2026-02-06', valor: 4000, pago: 4000, observacao: null, alteradoEm: '2026-12-18T10:00:00Z', alteradoPor: 'operador', movimentos: [] as unknown[] }],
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
        return new Response(JSON.stringify({ ...execucao, programacoes: [{ ...execucao.programacoes[0], pago: 0 }], faturas: [fatura, { ...fatura, atesteId: 32, atestada: false, numeroDocumento: 'NF 89' }] }))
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

  it('anula só o que não foi liquidado e mostra o histórico no lugar de alterar e excluir', async () => {
    const reforco = {
      id: 1, tipo: 'REFORCO', data: '2026-02-01', numero: '2026NE00013', valor: 5000, meses: { '2': 5000 },
      motivo: 'Mais um posto', registradoPor: 'maria', registradoEm: '2026-02-01T12:00:00Z',
    }
    const posts: unknown[] = []
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
      const u = String(url)
      if (init?.method === 'POST') {
        posts.push({ url: u, corpo: JSON.parse(String(init.body)) })
        return new Response(JSON.stringify({ id: 99 }), { status: 201 })
      }
      if (u.includes('/execucao')) return new Response(JSON.stringify({ ...execucao, empenhos: [{ ...empenho, movimentos: [reforco] }] }))
      if (u.includes('usuario-atual')) return new Response(JSON.stringify(usuarioTeste('ADMINISTRADOR', 'adm')))
      return new Response('[]')
    })
    await renderizar(AbaExecucao, { props: { contrato } })
    expect(await screen.findByText(/original/)).toHaveTextContent('55.000,00')
    expect(screen.queryByRole('button', { name: 'Alterar 2026NE00012' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Excluir 2026NE00012' })).not.toBeInTheDocument()

    await fireEvent.click(screen.getByRole('button', { name: 'Histórico: empenho 2026NE00012' }))
    const historico = await screen.findByRole('dialog', { name: /Histórico/ })
    expect(within(historico).getByText('Mais um posto')).toBeInTheDocument()
    await fireEvent.click(within(historico).getByRole('button', { name: 'Fechar' }))

    await fireEvent.click(await screen.findByRole('button', { name: 'Anular empenho 2026NE00012' }))
    const dialogo = await screen.findByRole('dialog', { name: 'Anular empenho 2026NE00012' })
    // janeiro já foi todo liquidado
    expect(within(dialogo).queryByLabelText('Janeiro')).not.toBeInTheDocument()
    await fireEvent.update(within(dialogo).getByLabelText('Fevereiro'), '5.000,01')
    await fireEvent.update(within(dialogo).getByLabelText('Data *'), '2026-01-05')
    await fireEvent.click(within(dialogo).getByRole('button', { name: 'Registrar anulação' }))
    expect(await within(dialogo).findByText('Informe o motivo')).toBeInTheDocument()
    expect(within(dialogo).getByText('Documento de 10/01/2026')).toBeInTheDocument()
    expect(posts).toHaveLength(0)

    await fireEvent.click(within(dialogo).getByRole('button', { name: 'Anular todo o saldo' }))
    await fireEvent.update(within(dialogo).getByLabelText('Data *'), '2026-03-05')
    await fireEvent.update(within(dialogo).getByLabelText('Motivo *'), 'Posto encerrado')
    await fireEvent.click(within(dialogo).getByRole('button', { name: 'Registrar anulação' }))
    await waitFor(() => expect(posts).toHaveLength(1))
    expect(posts[0]).toEqual({
      url: '/api/v1/empenhos/7/anulacao',
      corpo: { numero: null, data: '2026-03-05', motivo: 'Posto encerrado', meses: { '2': 5000 } },
    })
  })

  it('documento com movimento: só o Administrador Geral altera, exclui e paga sem ateste', async () => {
    const comMovimento = { ...empenho, movimentos: [{ id: 1, tipo: 'ANULACAO', numero: null, data: '2026-02-01', valor: 10, motivo: 'x', meses: { '1': 10 }, criadoEm: '2026-02-01T10:00:00Z', criadoPor: 'op' }] }
    const posts: { url: string; corpo: unknown }[] = []
    const simular = (geral: boolean) =>
      vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
        const u = String(url)
        if (init?.method === 'POST') {
          posts.push({ url: u, corpo: JSON.parse(String(init.body)) })
          return new Response(JSON.stringify({ id: 99 }), { status: 201 })
        }
        if (u.includes('/execucao')) return new Response(JSON.stringify({ ...execucao, empenhos: [comMovimento], programacoes: [{ ...execucao.programacoes[0], pago: 0 }] }))
        if (u.includes('usuario-atual')) return new Response(JSON.stringify(usuarioTeste('ADMINISTRADOR', 'adm', { administradorGeral: geral })))
        return new Response('[]')
      })
    simular(false)
    const comum = await renderizar(AbaExecucao, { props: { contrato } })
    expect(await screen.findByText('2026NE00012')).toBeInTheDocument()
    await waitFor(() => expect(screen.getByRole('button', { name: /Anular/ })).toBeInTheDocument())
    expect(screen.queryByRole('button', { name: 'Excluir 2026NE00012' })).not.toBeInTheDocument()
    comum.unmount()

    simular(true)
    await renderizar(AbaExecucao, { props: { contrato } })
    expect(await screen.findByRole('button', { name: 'Excluir 2026NE00012' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Alterar 2026NE00012' })).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('tab', { name: /Pagamentos/ }))
    await fireEvent.click(await screen.findByRole('button', { name: /Incluir pagamento/ }))
    const dialogo = await screen.findByRole('dialog', { name: /Incluir pagamento/ })
    const campo = within(dialogo).getByLabelText(/Programação de desembolso/) as HTMLInputElement
    campo.focus()
    await fireEvent.focus(campo)
    await fireEvent.update(campo, '2026PD')
    await fireEvent.click(await screen.findByRole('option', { name: /2026PD00056/ }))
    await fireEvent.click(within(dialogo).getByRole('checkbox', { name: /Pagar sem ateste/ }))
    await fireEvent.update(within(dialogo).getByLabelText('Número *'), 'NF 5')
    await fireEvent.update(within(dialogo).getByLabelText(/Valor do documento/), '100,00')
    await fireEvent.update(within(dialogo).getByLabelText('Pagamento *'), '2026-02-10')
    await fireEvent.click(within(dialogo).getByRole('button', { name: 'Salvar' }))
    await waitFor(() => expect(posts).toHaveLength(1))
    expect(posts[0]!.corpo).toMatchObject({ atesteId: null, tipoDocumento: 'NOTA_FISCAL', numeroDocumento: 'NF 5', valorDocumento: 100 })
  })

  it('liquida só fatura atestada e, ao pagar, retém os impostos da fatura da nota', async () => {
    const fatura = {
      atesteId: 31, atestada: true, competencia: '2026-02-01', tipoDocumento: 'NOTA_FISCAL', numeroDocumento: 'NF 88',
      dataEmissao: '2026-02-01', dataAteste: '2026-02-04', valorDocumento: 1000, valorAtestado: 1000, liquidado: 0, saldoALiquidar: 1000,
      valorAPagar: 1000, pago: 0, saldo: 1000,
    }
    const posts: { url: string; corpo: Record<string, unknown> }[] = []
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
      const u = String(url)
      if (init?.method === 'POST') {
        posts.push({ url: u, corpo: JSON.parse(String(init.body)) })
        return new Response(JSON.stringify({ id: 99 }), { status: 201 })
      }
      if (u.includes('/execucao')) {
        return new Response(JSON.stringify({ ...execucao, faturas: [fatura], programacoes: [{ ...execucao.programacoes[0], pago: 0, atesteId: 31 }] }))
      }
      if (u.endsWith('/regras-sistema')) {
        return new Response(JSON.stringify({ podeAlterar: false, regras: [{ codigo: 'DESPESA_ATESTE_ANTES_DA_LIQUIDACAO', opcoes: [], vigencias: [{ valor: 'EXIGE', inicio: '2000-01-01' }] }] }))
      }
      if (u.endsWith('/tributos-retencao')) {
        return new Response(JSON.stringify({ podeAlterar: false, tributos: [{ id: 5, nome: 'IRRF', descricao: null, vigencias: [{ id: 1, inicio: '2000-01-01', fim: null, motivo: 'x', registradoPor: 'x' }] }] }))
      }
      if (u.includes('usuario-atual')) return new Response(JSON.stringify(usuarioTeste('OPERADOR', 'op')))
      return new Response('[]')
    })
    await renderizar(AbaExecucao, { props: { contrato } })
    const escolher = async (dialogo: HTMLElement, rotulo: RegExp, texto: string, opcao: RegExp) => {
      const campo = within(dialogo).getByLabelText(rotulo) as HTMLInputElement
      campo.focus()
      await fireEvent.focus(campo)
      await fireEvent.update(campo, texto)
      await fireEvent.click(await screen.findByRole('option', { name: opcao }))
      await waitFor(() => expect(screen.queryByRole('listbox')).not.toBeInTheDocument())
    }

    await fireEvent.click(await screen.findByRole('tab', { name: /Notas de lançamento/ }))
    await fireEvent.click(await screen.findByRole('button', { name: /Incluir nota/ }))
    const nota = await screen.findByRole('dialog', { name: /Incluir nota/ })
    await fireEvent.update(within(nota).getByLabelText('Número *'), '40')
    await fireEvent.update(within(nota).getByLabelText('Data *'), '2026-02-05')
    await fireEvent.click(within(nota).getByRole('button', { name: 'Salvar' }))
    expect(await within(nota).findByText('Escolha a fatura atestada')).toBeInTheDocument()
    await escolher(nota, /Fatura atestada/, 'NF 8', /NF 88/)
    await fireEvent.click(within(nota).getByRole('button', { name: 'Salvar' }))
    await waitFor(() => expect(posts).toHaveLength(1))
    expect(posts[0]).toMatchObject({ url: '/api/v1/empenhos/7/notas-lancamento', corpo: { atesteId: 31, valor: 1000, mesReferencia: 2 } })

    await fireEvent.click(screen.getByRole('tab', { name: /Pagamentos/ }))
    await fireEvent.click(await screen.findByRole('button', { name: /Incluir pagamento/ }))
    const pagamento = await screen.findByRole('dialog', { name: /Incluir pagamento/ })
    await escolher(pagamento, /Programação de desembolso/, '2026PD', /2026PD00056/)
    expect(within(pagamento).getByText(/da nota de lançamento/)).toHaveTextContent('NF 88')
    await fireEvent.update(within(pagamento).getByLabelText('Pagamento *'), '2026-02-10')
    await fireEvent.click(within(pagamento).getByRole('button', { name: 'Incluir imposto retido' }))
    await fireEvent.click(within(pagamento).getByRole('button', { name: 'Salvar' }))
    expect(await within(pagamento).findByText(/ou apague a linha/)).toBeInTheDocument()
    await fireEvent.click(within(pagamento).getByLabelText('Imposto *'))
    await fireEvent.click(await screen.findByRole('option', { name: /IRRF/ }))
    await fireEvent.update(within(pagamento).getByLabelText('Valor retido (R$) *'), '48,00')
    expect(within(pagamento).getByText(/O fornecedor recebe/)).toHaveTextContent(/48,00.*952,00/)
    await fireEvent.click(within(pagamento).getByRole('button', { name: 'Salvar' }))
    await waitFor(() => expect(posts).toHaveLength(2))
    expect(posts[1]!.corpo).toMatchObject({ atesteId: 31, valorDocumento: 1000, retencoes: [{ tributoId: 5, valor: 48 }] })
  })
})
