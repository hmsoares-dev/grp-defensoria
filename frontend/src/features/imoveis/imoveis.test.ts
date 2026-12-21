import { screen, waitFor } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar, usuarioTeste } from '../../test/renderizar'
import { moduloDaRota, telasDoModulo } from '../inicio/modulos'
import AbaContas from './AbaContas.vue'
import { dadosDoImovel, type Imovel, type ItemApoio, respostaLegivel } from './imoveis'
import PainelImoveisPage from './PainelImoveisPage.vue'

vi.mock('vue-echarts', () => ({
  default: { props: ['option'], template: '<div data-testid="grafico">{{ option.series.length }} séries</div>' },
}))

afterEach(() => vi.restoreAllMocks())

const imovel = {
  id: 7,
  nome: 'Unidade Campinas',
  sigla: 'UCAMP',
  regionalId: 1,
  regional: 'Regional Campinas',
  tipoImovelId: 3,
  tipoImovel: 'Alugado',
  ocupacao: 'ALUGADO',
  ativo: true,
  municipio: 'Campinas',
  uf: 'SP',
  areaConstruida: 800,
  caracteristicas: { '3': 'SIM' },
  criadoPor: 'x',
  criadoEm: '2026-12-20T10:00:00Z',
} as unknown as Imovel

describe('regras do módulo', () => {
  it('respostas das características ficam legíveis', () => {
    const simNao = { tipoResposta: 'SIM_NAO', unidadeMedida: null } as ItemApoio
    const numero = { tipoResposta: 'NUMERO', unidadeMedida: 'salas' } as ItemApoio
    expect(respostaLegivel('SIM', simNao)).toBe('Sim')
    expect(respostaLegivel('NAO', simNao)).toBe('Não')
    expect(respostaLegivel('12.5', numero)).toBe('12,5 salas')
    expect(respostaLegivel(undefined, numero)).toBe('—')
  })

  it('formulário parte dos dados do imóvel, sem campos de controle', () => {
    const d = dadosDoImovel(imovel)
    expect(d.nome).toBe('Unidade Campinas')
    expect(d.caracteristicas).toEqual({ '3': 'SIM' })
    expect('criadoPor' in d).toBe(false)
  })

  it('menu do módulo e rotas', () => {
    expect(moduloDaRota('/imoveis/7')).toBe('imoveis')
    expect(telasDoModulo('imoveis').map((t) => t.para)).toEqual(['/imoveis', '/imoveis/pesquisa', '/imoveis/novo'])
    expect(telasDoModulo('tabelas').some((t) => t.para === '/tabelas/imoveis/regionais')).toBe(true)
  })
})

describe('telas de imóveis', () => {
  it('painel agrupa as Unidades por regional e mostra os avisos', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) => {
      const u = String(url)
      if (u.endsWith('/usuario-atual')) return new Response(JSON.stringify(usuarioTeste('CONSULTA')))
      if (u.includes('/apoio-imoveis/REGIONAL'))
        return new Response(JSON.stringify([{ id: 1, tipo: 'REGIONAL', codigo: null, descricao: 'Regional Campinas', tipoResposta: null, unidadeMedida: null, ativo: true }]))
      if (u.includes('/imoveis/painel'))
        return new Response(
          JSON.stringify({
            ano: 2026,
            unidades: [
              {
                imovelId: 7, nome: 'Unidade Campinas', sigla: null, regionalId: 1, tipoImovelId: 3, ocupacao: 'ALUGADO', municipio: 'Campinas',
                areaConstruida: 800, custeio: 2400, investimento: 10000, total: 12400, custoM2: 3,
                investimentoAcumulado: 10000, porGrupo: {}, avisos: 2, vencidos: 1,
              },
            ],
            avisos: [{ imovelId: 7, imovel: 'Unidade Campinas', gravidade: 'VENCIDO', mensagem: 'AVCB vencido em 10/01/2024', data: '2024-01-10', aba: 'documentos' }],
          }),
        )
      return new Response('[]')
    })
    await renderizar(PainelImoveisPage)
    expect(await screen.findByText(/AVCB vencido em 10\/01\/2024/)).toBeTruthy()
    await waitFor(() => expect(screen.getAllByText('Regional Campinas').length).toBeGreaterThan(0))
    expect(screen.getAllByText(/12\.400,00/).length).toBeGreaterThan(0)
  })

  it('contas mostram as faturas do ano por mês e o total', async () => {
    const ano = new Date().getFullYear()
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) => {
      const u = String(url)
      if (u.endsWith('/usuario-atual')) return new Response(JSON.stringify(usuarioTeste('OPERADOR')))
      if (u.includes('/imoveis/7/contas'))
        return new Response(
          JSON.stringify([
            {
              id: 1, tipoServicoId: 2, tipoServico: 'Energia elétrica', unidadeConsumo: 'kWh', fornecedor: 'CPFL Paulista',
              identificador: '4001', contratoId: null, contrato: null, diaVencimento: 15, ativo: true, observacao: null,
              faturas: [
                { id: 1, ano, mes: 1, vencimento: null, valor: 500, consumo: 1000, numeroDocumento: null, dataPagamento: null, observacao: null },
                { id: 2, ano, mes: 2, vencimento: null, valor: 512.4, consumo: 1100, numeroDocumento: null, dataPagamento: null, observacao: null },
              ],
            },
          ]),
        )
      return new Response('[]')
    })
    await renderizar(AbaContas, { props: { imovel } })
    expect(await screen.findByText('Energia elétrica')).toBeTruthy()
    expect(screen.getByText('512,4')).toBeTruthy()
    expect(screen.getAllByText(/1\.012,40/).length).toBe(2)
    expect(screen.getByText('2.100 kWh')).toBeTruthy()
  })
})
