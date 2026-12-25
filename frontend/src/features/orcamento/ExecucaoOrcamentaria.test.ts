import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar, usuarioTeste } from '../../test/renderizar'
import AlteracaoPage from './AlteracaoPage.vue'
import SaldoDotacoesPage from './SaldoDotacoesPage.vue'

const ref = (id: number, codigo: string, descricao = `DESC ${codigo}`) => ({ id, codigo, descricao })
const dotacao = (id: number, natureza: string, criadaPorAlteracao: number | null = null) => ({
  id,
  unidadeGestora: ref(3, '420101', 'Defensoria Geral'),
  programaTrabalho: '04.122.4830.5830',
  funcao: ref(1, '04'),
  subfuncao: ref(2, '122'),
  programa: ref(3, '4830'),
  acao: ref(4, '5830', 'Manutenção administrativa'),
  natureza: ref(5, natureza, 'MATERIAL DE CONSUMO'),
  fonte: ref(1, '001.001.001', 'Tesouro'),
  criadaPorAlteracao,
})
const valores = (v: Partial<Record<string, number>>) => ({
  inicial: 0, suplementado: 0, reduzido: 0, atualizada: 0, empenhado: 0, liquidado: 0, pago: 0, disponivel: 0, ...v,
})
const loa = { id: 1, exercicio: 2027, situacao: 'PUBLICADA', despesaFixada: 1500, quantidadeDotacoes: 2 }

function api(extra: (u: string) => unknown | undefined = () => undefined) {
  return vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) => {
    const u = String(url)
    const resposta = extra(u)
    if (resposta !== undefined) return new Response(JSON.stringify(resposta))
    if (u.endsWith('/loas')) return new Response(JSON.stringify([loa]))
    if (u.includes('/usuario-atual')) return new Response(JSON.stringify(usuarioTeste('GESTOR', 'g')))
    if (u.includes('/saldos'))
      return new Response(
        JSON.stringify({
          itens: [
            { dotacao: dotacao(10, '3.3.90.30'), valores: valores({ inicial: 1000, reduzido: 700, atualizada: 300, empenhado: 300 }) },
            { dotacao: dotacao(11, '4.4.90.52', 2), valores: valores({ suplementado: 400, atualizada: 400, disponivel: 400 }) },
          ],
          totais: valores({ inicial: 1000, suplementado: 400, reduzido: 700, atualizada: 700, empenhado: 300, disponivel: 400 }),
        }),
      )
    return new Response('[]')
  })
}

describe('Execução orçamentária', () => {
  afterEach(() => vi.restoreAllMocks())

  it('mostra o saldo das dotações com os totais e a dotação criada por crédito', async () => {
    api()
    await renderizar(SaldoDotacoesPage)
    expect(await screen.findByText('Total (2 dotações)')).toBeTruthy()
    expect(screen.getByText(/criada pela alteração nº 2/)).toBeTruthy()
    expect(screen.getAllByText('R$ 400,00').length).toBeGreaterThan(0)
  })

  it('rascunho de remanejamento mostra reduções, acréscimos e a diferença, sem botão de efetivar para o Gestor', async () => {
    api((u) =>
      u.endsWith('/alteracoes-orcamentarias/5')
        ? {
            id: 5, exercicio: 2027, numero: 1, tipo: 'REMANEJAMENTO', recurso: null, tipoAto: 'Decreto', numeroAto: '70.001',
            dataAto: '2027-03-10', dataPublicacao: null, justificativa: null, situacao: 'RASCUNHO', efetivadaEm: null,
            efetivadaPor: null, totalAcrescimos: 800, totalReducoes: 700, criadoEm: '2027-03-01T10:00:00Z', criadoPor: 'gestor',
            itens: [
              { id: 1, operacao: 'REDUCAO', dotacaoNova: false, dotacao: dotacao(10, '3.3.90.30'), valor: 700, saldoAtual: valores({ disponivel: 700 }) },
              { id: 2, operacao: 'ACRESCIMO', dotacaoNova: false, dotacao: dotacao(12, '3.3.90.39'), valor: 800, saldoAtual: valores({ disponivel: 500 }) },
            ],
          }
        : undefined,
    )
    await renderizar(AlteracaoPage, { props: { id: 5 } })
    expect(await screen.findByText('Alteração nº 1/2027')).toBeTruthy()
    expect(screen.getByText('Reduções (de onde sai o valor)')).toBeTruthy()
    expect(screen.getByText('Acréscimos (dotações que recebem)')).toBeTruthy()
    await waitFor(() => expect(screen.getByText('R$ 100,00')).toBeTruthy())
    expect(screen.queryByRole('button', { name: /Efetivar/ })).toBeNull()
    expect(screen.getByRole('button', { name: /Adicionar redução/ })).toBeTruthy()
  })

  it('pede justificativa quando a efetivação troca a fonte de recurso', async () => {
    const rascunho = {
      id: 6, exercicio: 2027, numero: 2, tipo: 'REMANEJAMENTO', recurso: null, tipoAto: 'Decreto', numeroAto: '70.002',
      dataAto: '2027-03-10', dataPublicacao: null, justificativa: null, justificativaFontes: null, situacao: 'RASCUNHO',
      efetivadaEm: null, efetivadaPor: null, totalAcrescimos: 0, totalReducoes: 0, criadoEm: '2027-03-01T10:00:00Z',
      criadoPor: 'gestor', itens: [],
    }
    const corpos: { justificativaFontes: string | null }[] = []
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
      const u = String(url)
      if (u.endsWith('/usuario-atual')) return new Response(JSON.stringify(usuarioTeste('ADMINISTRADOR')))
      if (u.endsWith('/efetivacao')) {
        const corpo = JSON.parse(String(init?.body))
        corpos.push(corpo)
        return corpo.justificativaFontes
          ? new Response(JSON.stringify({ ...rascunho, ...corpo, situacao: 'EFETIVADA', efetivadaEm: '2027-03-11T10:00:00Z', efetivadaPor: 'admin' }))
          : new Response(JSON.stringify({ detail: 'Esta alteração troca a fonte de recurso.', confirmar: true }), { status: 409 })
      }
      if (u.endsWith('/alteracoes-orcamentarias/6')) return new Response(JSON.stringify(rascunho))
      return new Response('[]')
    })
    await renderizar(AlteracaoPage, { props: { id: 6 } })
    await fireEvent.click(await screen.findByRole('button', { name: /Efetivar/ }))
    await fireEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Efetivar' }))

    expect(await screen.findByText('Esta alteração troca a fonte de recurso.')).toBeTruthy()
    const efetivar = screen.getByRole('button', { name: 'Efetivar com justificativa' })
    expect(efetivar).toBeDisabled()
    await fireEvent.update(screen.getByLabelText(/Justificativa \(norma/), 'Decreto 70.002, art. 5º')
    await fireEvent.click(efetivar)
    await waitFor(() => expect(corpos).toEqual([{ justificativaFontes: null }, { justificativaFontes: 'Decreto 70.002, art. 5º' }]))
  })
})
