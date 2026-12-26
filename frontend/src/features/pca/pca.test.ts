import { fireEvent, screen, waitFor } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar, usuarioTeste } from '../../test/renderizar'
import { urlModeloDemandas, urlPlanilhaDemandas } from '../licitacoes/licitacoes'
import DemandaPage from './DemandaPage.vue'
import DemandasPage from './DemandasPage.vue'

afterEach(() => vi.restoreAllMocks())

function demanda(id: number, numero: number, objeto: string, valorTotal: number) {
  return {
    id, ano: 2027, numero, numeroAno: `${numero}/2026`, unidadeGestora: { id: 1, codigo: '420101', nome: 'DPG', sigla: 'DPG' },
    uasg: '990037', anoDocumento: 2026, unidadeRequisitante: 'Regional', responsaveis: [], objeto, justificativa: 'x', categoria: 'Material',
    dataDesejada: '2027-03-01', prioridade: 'ALTA', contratacaoVigente: null, situacao: 'RASCUNHO', enviadaEm: null,
    analisadaEm: null, analisadaPor: null, parecerAnalise: null, valorTotal, itens: [], acompanhamentos: [], relacionadas: [], relacionadaPor: [], editadoPor: 'ana', criadoPor: 'ana', criadoEm: '2026-12-21T10:00:00Z',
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
    await fireEvent.click(screen.getByText('Valor total'))
    expect(ordem()).toEqual(['Toner', 'Cadeiras', 'Notebooks'])
    await fireEvent.click(screen.getByText('Valor total'))
    expect(ordem()).toEqual(['Notebooks', 'Cadeiras', 'Toner'])
    await fireEvent.click(screen.getByText('Nº do DFD'))
    expect(ordem()).toEqual(['Toner', 'Cadeiras', 'Notebooks'])
  })

  it('DFD: seções do documento do Compras.gov.br e classe escolhida no catálogo', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) => {
      const u = String(url)
      if (u.endsWith('/usuario-atual')) return new Response(JSON.stringify(usuarioTeste('GESTOR', 'teste', { acessos: { pca: 'COMPLETO', 'pca.demandas': 'COMPLETO' } })))
      if (u.endsWith('/pca/catalogo')) return new Response(JSON.stringify([{ tipo: 'MATERIAL', codigo: '7025', nome: 'EQUIPAMENTOS DE ENTRADA DE DADOS' }]))
      if (u.endsWith('/licitacoes/dominios')) return new Response(JSON.stringify({ tabelas: {}, secoes: [] }))
      return new Response('[]')
    })
    await renderizar(DemandaPage)
    for (const t of ['1. Informações gerais', '2. Justificativa de necessidade', '3.1 Materiais', '3.2 Serviços', '4. Responsáveis'])
      expect(await screen.findByText(t)).toBeTruthy()
    expect(screen.getByLabelText('Área requisitante *')).toBeTruthy()
    expect(screen.getByLabelText('Data da conclusão da contratação *')).toBeTruthy()
    await fireEvent.click(await screen.findByLabelText('Classe *'))
    await fireEvent.click(await screen.findByText('EQUIPAMENTOS DE ENTRADA DE DADOS (7025)'))
    expect((screen.getByLabelText('Classe *') as HTMLInputElement).value).toContain('7025')
    // Sem catálogo de serviços, o grupo é digitado
    await fireEvent.click(await screen.findByText('Adicionar serviço'))
    expect(await screen.findByLabelText('Grupo (nome) *')).toBeTruthy()
  })

  it('DFD: pesquisa o PDM e preenche código, nome e classe', async () => {
    const pedidos: string[] = []
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) => {
      const u = String(url)
      if (u.endsWith('/usuario-atual')) return new Response(JSON.stringify(usuarioTeste('GESTOR', 'teste', { acessos: { pca: 'COMPLETO', 'pca.demandas': 'COMPLETO' } })))
      if (u.endsWith('/pca/catalogo')) return new Response(JSON.stringify([{ tipo: 'MATERIAL', codigo: '7040', nome: 'EQUIPAMENTOS DE ENTRADA DE DADOS' }]))
      if (u.endsWith('/pdm/situacao')) return new Response(JSON.stringify({ total: 1, atualizadoEm: null }))
      if (u.includes('/catalogo/pdm?')) {
        pedidos.push(u)
        return new Response(JSON.stringify([{ codigo: '13836', nome: 'EQUIPAMENTO VIDEOCONFERÊNCIA', classeCodigo: '7040', classeNome: 'EQUIPAMENTOS DE ENTRADA DE DADOS' }]))
      }
      if (u.endsWith('/licitacoes/dominios')) return new Response(JSON.stringify({ tabelas: {}, secoes: [] }))
      return new Response('[]')
    })
    await renderizar(DemandaPage)
    const campo = (await screen.findByLabelText('PDM (pesquise pelo nome ou código)')) as HTMLInputElement
    // Os campos só aceitam foco depois que o acesso do usuário chega
    await waitFor(() => {
      campo.focus()
      expect(document.activeElement).toBe(campo)
    })
    await fireEvent.update(campo, 'video')
    await fireEvent.click(await screen.findByText('EQUIPAMENTO VIDEOCONFERÊNCIA (13836)'))
    expect(pedidos.some((u) => u.includes('busca=video'))).toBe(true)
    expect(campo.value).toBe('EQUIPAMENTO VIDEOCONFERÊNCIA (13836)')
    expect((screen.getByLabelText('Classe *') as HTMLInputElement).value).toBe('EQUIPAMENTOS DE ENTRADA DE DADOS (7040)')
  })
})
