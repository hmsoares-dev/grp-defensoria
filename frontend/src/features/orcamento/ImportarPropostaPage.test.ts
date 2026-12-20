import { fireEvent, screen, waitFor } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar } from '../../test/renderizar'
import ImportarPropostaPage from './ImportarPropostaPage.vue'

const previaPlanilha = {
  etapa: 'POS',
  origem: 'PLANILHA',
  exercicio: null,
  unidadeCodigo: null,
  unidadeNome: null,
  totalUnidade: null,
  totalLido: 1500,
  unidadeGestoraSugeridaId: 1,
  classificacoes: [
    { tipo: 'ACAO', codigo: '5600', descricaoLei: '', existente: true, descricaoAtual: 'ATENDIMENTO' },
    { tipo: 'NATUREZA', codigo: '3.3.00.00', descricaoLei: 'OUTRAS DESPESAS CORRENTES', existente: true, descricaoAtual: 'OUTRAS DESPESAS CORRENTES' },
  ],
  fontes: [{ codigoLoa: '001.001.001', descricaoLoa: 'Tesouro', fonteSugeridaId: 3 }],
  linhas: [
    { linhaPlanilha: 2, ugCodigo: '420030', unidadeGestoraId: 2, funcao: '03', subfuncao: '092', programa: '4815', acao: '5600', natureza: '3.3.00.00', fonteCodigo: '001.001.001', valor: 1000 },
    { linhaPlanilha: 3, ugCodigo: null, unidadeGestoraId: null, funcao: '03', subfuncao: '092', programa: '4815', acao: '5600', natureza: '3.3.00.00', fonteCodigo: '001.001.001', valor: 500 },
  ],
  avisos: ['Linha 4: natureza "abc" inválida, linha ignorada.'],
}

function mockApi(previa: unknown) {
  return vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
    const u = String(url)
    if (u.endsWith('/importacao-propostas/pos/leitura')) return new Response(JSON.stringify(previa))
    if (u.endsWith('/importacao-propostas/pos') && init?.method === 'POST') {
      return new Response(JSON.stringify({ exercicio: 2027, etapa: 'POS', dotacoesGravadas: 1, valoresApagados: 3, classificacoesCriadas: 0, classificacoesAtualizadas: 0, fontesCriadas: 0, total: 1700 }))
    }
    if (u.includes('/arquivos')) return new Response(JSON.stringify({ id: 1 }), { status: 201 })
    if (u.includes('/unidades-gestoras')) {
      return new Response(JSON.stringify([{ id: 1, codigo: '420101', nome: 'DPG' }, { id: 2, codigo: '420030', nome: 'FAJ' }]))
    }
    if (u.includes('/fontes-recurso')) return new Response(JSON.stringify([{ id: 3, codigo: '001.001.001', descricao: 'Tesouro' }]))
    return new Response('[]')
  })
}

describe('ImportarPropostaPage', () => {
  afterEach(() => vi.restoreAllMocks())

  it('lê a planilha da POS, mostra a UG de cada linha e grava com a opção de apagar o que não veio', async () => {
    const fetch = mockApi(previaPlanilha)
    const { container } = await renderizar(ImportarPropostaPage, { props: { etapa: 'pos' } })

    expect(screen.getByText('Importar POS do PDF ou do Excel')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Baixar planilha modelo' })).toBeInTheDocument()
    const input = container.querySelector('input[type=file]') as HTMLInputElement
    expect(input.accept).toContain('.xlsx')
    await fireEvent.change(input, { target: { files: [new File(['x'], 'POS 2027.xlsx')] } })
    expect(screen.queryByLabelText('Unidade orçamentária')).not.toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: /Ler arquivo/ }))

    expect(await screen.findByText(/Encontrei 2 dotação\(ões\) na planilha/)).toBeInTheDocument()
    expect(screen.getByText(/natureza "abc" inválida/)).toBeInTheDocument()
    expect(await screen.findByText('420030')).toBeInTheDocument()
    expect(screen.getByText('UG padrão')).toBeInTheDocument()

    const valores = screen.getAllByLabelText('Valor de 03.092.4815.5600 3.3.00.00 001.001.001')
    await fireEvent.update(valores[1], '700,00')
    await fireEvent.click(screen.getByRole('checkbox', { name: /Apagar os valores de POS/ }))
    await fireEvent.click(screen.getByRole('button', { name: /Gravar na POS 2027/ }))

    expect(await screen.findByText(/POS 2027 gravada/)).toBeInTheDocument()
    expect(screen.getByText(/3 valor\(es\) antigo\(s\) apagado\(s\)/)).toBeInTheDocument()
    const post = fetch.mock.calls.find(([u, i]) => String(u).endsWith('/importacao-propostas/pos') && i?.method === 'POST')!
    const corpo = JSON.parse(String(post[1]!.body))
    expect(corpo).toMatchObject({ exercicio: 2027, unidadeGestoraId: 1, substituir: true })
    expect(corpo.linhas.map((l: { unidadeGestoraId: number | null; valor: number }) => [l.unidadeGestoraId, l.valor])).toEqual([
      [2, 1000],
      [null, 700],
    ])
    expect(corpo.fontes).toEqual([{ codigoLoa: '001.001.001', fonteId: 3, descricao: null }])
    await waitFor(() => expect(fetch.mock.calls.some(([u]) => String(u).endsWith('/propostas-orcamentarias/2027/pos/arquivos'))).toBe(true))
  })

  it('na PLOA aceita só PDF e mostra o erro da leitura', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) => {
      if (String(url).endsWith('/importacao-propostas/ploa/leitura')) {
        return new Response(JSON.stringify({ detail: 'Não achei no arquivo a programação da unidade orçamentária 42001.' }), { status: 422 })
      }
      return new Response('[]')
    })
    const { container } = await renderizar(ImportarPropostaPage, { props: { etapa: 'ploa' } })
    expect(screen.getByText('Importar PLOA do PDF')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Baixar planilha modelo' })).not.toBeInTheDocument()
    const input = container.querySelector('input[type=file]') as HTMLInputElement
    expect(input.accept).not.toContain('.xlsx')
    await fireEvent.change(input, { target: { files: [new File(['x'], 'ploa.pdf')] } })
    await fireEvent.click(screen.getByRole('button', { name: /Ler arquivo/ }))
    expect(await screen.findByText('Não achei no arquivo a programação da unidade orçamentária 42001.')).toBeInTheDocument()
  })
})
