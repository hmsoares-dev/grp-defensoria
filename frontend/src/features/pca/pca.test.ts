import { fireEvent, screen } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar, usuarioTeste } from '../../test/renderizar'
import { urlModeloDemandas, urlPlanilhaDemandas } from '../licitacoes/licitacoes'
import DemandasPage from './DemandasPage.vue'

afterEach(() => vi.restoreAllMocks())

function demanda(id: number, numero: number, objeto: string, valorTotal: number) {
  return {
    id, ano: 2027, numero, numeroAno: `${numero}/2027`, unidadeGestora: { id: 1, codigo: '420101', nome: 'DPG', sigla: 'DPG' },
    unidadeRequisitante: 'Regional', responsavel: 'Ana', objeto, justificativa: 'x', categoriaPca: 1, categoria: 'Material',
    dataDesejada: '2027-03-01', prioridade: 'ALTA', contratacaoVigente: null, situacao: 'RASCUNHO', enviadaEm: null,
    analisadaEm: null, analisadaPor: null, parecerAnalise: null, valorTotal, itens: [], criadoPor: 'ana', criadoEm: '2026-12-21T10:00:00Z',
  }
}

describe('planilhas do PCA', () => {
  it('endereços da planilha das demandas e do modelo', () => {
    expect(urlPlanilhaDemandas({ ano: 2027, situacao: 'ENVIADA' })).toBe('/pca/demandas/planilha?ano=2027&situacao=ENVIADA')
    expect(urlPlanilhaDemandas({ ano: null, situacao: null })).toBe('/pca/demandas/planilha')
    expect(urlModeloDemandas(2027)).toBe('/pca/demandas/planilha-modelo?ano=2027')
  })

  it('demandas: baixar, importar e ordenar clicando no cabeçalho', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) => {
      const u = String(url)
      if (u.endsWith('/usuario-atual')) return new Response(JSON.stringify(usuarioTeste('GESTOR', 'teste', { acessos: { pca: 'COMPLETO', 'pca.demandas': 'COMPLETO' } })))
      if (u.includes('/pca/demandas'))
        return new Response(JSON.stringify([demanda(1, 2, 'Cadeiras', 500), demanda(2, 10, 'Notebooks', 9000), demanda(3, 1, 'Toner', 80)]))
      return new Response('[]')
    })
    await renderizar(DemandasPage)
    await screen.findByText('Cadeiras')
    expect(screen.getByRole('button', { name: /Baixar em Excel/ })).toBeTruthy()
    expect(await screen.findByRole('button', { name: /Importar planilha/ })).toBeTruthy()

    const ordem = () => screen.getAllByText(/^(Cadeiras|Notebooks|Toner)$/).map((e) => e.textContent?.trim().split(' ')[0])
    await fireEvent.click(screen.getByText('Valor estimado'))
    expect(ordem()).toEqual(['Toner', 'Cadeiras', 'Notebooks'])
    await fireEvent.click(screen.getByText('Valor estimado'))
    expect(ordem()).toEqual(['Notebooks', 'Cadeiras', 'Toner'])
    await fireEvent.click(screen.getByText('Demanda'))
    expect(ordem()).toEqual(['Toner', 'Cadeiras', 'Notebooks'])
  })
})
