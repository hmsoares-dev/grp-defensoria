import { fireEvent, screen, waitFor } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar } from '../../test/renderizar'
import ImportarLoaPage from './ImportarLoaPage.vue'

const previa = {
  exercicio: 2026,
  numeroLei: '18.387',
  dataLei: '2026-01-06',
  unidadeCodigo: '42001',
  unidadeNome: 'DEFENSORIA PÚBLICA DO ESTADO',
  totalUnidade: 235954,
  totalLido: 235954,
  unidadeGestoraSugeridaId: 1,
  loaExistente: null,
  classificacoes: [
    { tipo: 'FUNCAO', codigo: '03', descricaoLei: 'ESSENCIAL À JUSTIÇA', existente: true, descricaoAtual: 'ESSENCIAL À JUSTIÇA' },
    { tipo: 'SUBFUNCAO', codigo: '092', descricaoLei: 'REPRESENTAÇÃO JUDICIAL EXTRAJUDICIAL', existente: true, descricaoAtual: 'REPRESENTAÇÃO JUDICIAL E EXTRAJUDICIAL' },
    { tipo: 'PROGRAMA', codigo: '4200', descricaoLei: 'ASSISTÊNCIA JURÍDICA', existente: false, descricaoAtual: null },
    { tipo: 'ACAO', codigo: '5795', descricaoLei: 'AÇÕES DE COMUNICAÇÃO', existente: false, descricaoAtual: null },
    { tipo: 'NATUREZA', codigo: '3.3.00.00', descricaoLei: 'OUTRAS DESPESAS CORRENTES', existente: true, descricaoAtual: 'OUTRAS DESPESAS CORRENTES' },
  ],
  fontes: [
    { codigoLoa: '1.760.20', descricaoLoa: 'Recursos Vinculados - Vinculados Estaduais', fonteSugeridaId: 7 },
    { codigoLoa: '1.799.20', descricaoLoa: 'Recursos Vinculados - Vinculados Estaduais', fonteSugeridaId: null },
  ],
  linhas: [
    { funcao: '03', subfuncao: '092', programa: '4200', acao: '5795', natureza: '3.3.00.00', grupo: 'OUTRAS DESPESAS CORRENTES', fonteCodigoLoa: '1.760.20', valor: 235884 },
    { funcao: '03', subfuncao: '092', programa: '4200', acao: '5795', natureza: '3.3.00.00', grupo: 'OUTRAS DESPESAS CORRENTES', fonteCodigoLoa: '1.799.20', valor: 70 },
  ],
  avisos: [],
}

describe('ImportarLoaPage', () => {
  afterEach(() => vi.restoreAllMocks())

  it('lê o PDF, deixa corrigir valor e descrição e grava o que foi conferido', async () => {
    const fetch = vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
      const u = String(url)
      if (u.endsWith('/importacao-loa/leitura')) return new Response(JSON.stringify(previa))
      if (u.endsWith('/importacao-loa') && init?.method === 'POST') {
        return new Response(JSON.stringify({ exercicio: 2026, loaCriada: true, dotacoesCriadas: 2, dotacoesAtualizadas: 0, classificacoesCriadas: 2, classificacoesAtualizadas: 0, fontesCriadas: 1, total: 236070 }))
      }
      if (u.includes('/arquivos')) return new Response(JSON.stringify({ id: 1 }), { status: 201 })
      if (u.includes('/unidades-gestoras')) return new Response(JSON.stringify([{ id: 1, codigo: '420101', nome: 'DPG' }]))
      if (u.includes('/fontes-recurso')) return new Response(JSON.stringify([{ id: 7, codigo: '176.020.002', descricao: 'FAJ' }]))
      return new Response('[]')
    })
    const { container } = await renderizar(ImportarLoaPage)

    const input = container.querySelector('input[type=file]') as HTMLInputElement
    const pdf = new File(['%PDF'], 'LOA 2026.pdf', { type: 'application/pdf' })
    await fireEvent.change(input, { target: { files: [pdf] } })
    await fireEvent.click(screen.getByRole('button', { name: /Ler arquivo/ }))

    expect(await screen.findByText(/Encontrei 2 dotação/)).toBeInTheDocument()
    expect(screen.getByText('Na lei: REPRESENTAÇÃO JUDICIAL EXTRAJUDICIAL')).toBeInTheDocument()

    await fireEvent.update(screen.getByLabelText('Descrição de Ação 5795'), 'AÇÕES DE COMUNICAÇÃO (ajustada)')
    await fireEvent.update(screen.getByLabelText('Valor de 03.092.4200.5795 3.3.00.00 1.760.20'), '236.000,00')
    await fireEvent.click(screen.getByRole('button', { name: /Gravar na LOA 2026/ }))

    expect(await screen.findByText(/LOA 2026 gravada/)).toBeInTheDocument()
    const post = fetch.mock.calls.find(([u, i]) => String(u).endsWith('/importacao-loa') && i?.method === 'POST')!
    const corpo = JSON.parse(String(post[1]!.body))
    expect(corpo.exercicio).toBe(2026)
    expect(corpo.unidadeGestoraId).toBe(1)
    expect(corpo.linhas[0].valor).toBe(236000)
    expect(corpo.classificacoes).toContainEqual({ tipo: 'ACAO', codigo: '5795', descricao: 'AÇÕES DE COMUNICAÇÃO (ajustada)' })
    expect(corpo.fontes).toEqual([
      { codigoLoa: '1.760.20', fonteId: 7, descricao: null },
      { codigoLoa: '1.799.20', fonteId: null, descricao: 'Recursos Vinculados - Vinculados Estaduais' },
    ])
    await waitFor(() => expect(fetch.mock.calls.some(([u]) => String(u).endsWith('/loas/2026/arquivos'))).toBe(true))
  })

  it('mostra o erro quando o arquivo não é a LOA', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) => {
      if (String(url).endsWith('/importacao-loa/leitura')) {
        return new Response(JSON.stringify({ detail: 'Não achei no arquivo a programação da unidade orçamentária 42001.' }), { status: 422 })
      }
      return new Response('[]')
    })
    const { container } = await renderizar(ImportarLoaPage)
    const input = container.querySelector('input[type=file]') as HTMLInputElement
    await fireEvent.change(input, { target: { files: [new File(['x'], 'x.pdf')] } })
    await fireEvent.click(screen.getByRole('button', { name: /Ler arquivo/ }))
    expect(await screen.findByText(/Não achei no arquivo/)).toBeInTheDocument()
  })
})
