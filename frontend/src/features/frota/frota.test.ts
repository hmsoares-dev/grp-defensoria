import { fireEvent, screen, waitFor } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar, usuarioTeste } from '../../test/renderizar'
import { moduloDaRota } from '../inicio/modulos'
import AtestadoPage from './AtestadoPage.vue'
import { parametrosAtestado, periodo, prazoDoAtestado, regraDoPrazo, rotuloCompetencia, totalGasto } from './frota'
import PainelFrotaPage from './PainelFrotaPage.vue'
import UnidadesPage from './UnidadesPage.vue'

vi.mock('vue-echarts', () => ({
  default: { props: ['option'], template: '<div data-testid="grafico">{{ option.series.length }} séries</div>' },
}))

const usuario = (perfil: string) =>
  new Response(JSON.stringify(usuarioTeste(perfil, 'x')))

afterEach(() => vi.restoreAllMocks())

describe('regras de período e prazo', () => {
  it('período mensal ou da quinzena', () => {
    expect(periodo('LOCACAO', 2026, 10, null)).toEqual({ inicio: '2026-10-01', fim: '2026-10-31' })
    // a quinzena que ficou no formulário não vale para o atestado mensal
    expect(periodo('APLICATIVO', 2026, 10, 1)).toEqual({ inicio: '2026-10-01', fim: '2026-10-31' })
    expect(periodo('COMBUSTIVEL', 2026, 2, 1)).toEqual({ inicio: '2026-02-01', fim: '2026-02-15' })
    expect(periodo('COMBUSTIVEL', 2026, 2, 2)).toEqual({ inicio: '2026-02-16', fim: '2026-02-28' })
  })

  it('prazo no dia da regra: mesmo mês só na 1ª quinzena do combustível', () => {
    expect(regraDoPrazo('LOCACAO', 1)).toBe('FROTA_PRAZO_LOCACAO')
    expect(regraDoPrazo('COMBUSTIVEL', 2)).toBe('FROTA_PRAZO_COMBUSTIVEL_2')
    expect(prazoDoAtestado('LOCACAO', 2026, 10, null, 10)).toBe('2026-11-10')
    expect(prazoDoAtestado('APLICATIVO', 2026, 12, null, 8)).toBe('2027-01-08')
    expect(prazoDoAtestado('COMBUSTIVEL', 2026, 2, 1, 20)).toBe('2026-02-20')
    expect(prazoDoAtestado('COMBUSTIVEL', 2026, 12, 2, 5)).toBe('2027-01-05')
  })

  it('rótulos, filtros e totais', () => {
    expect(rotuloCompetencia(10, 2026, 1)).toBe('1ª quinzena de outubro/2026')
    expect(rotuloCompetencia(10, 2026, 0)).toBe('Outubro/2026')
    expect(parametrosAtestado({ ano: 2026, mes: 10, tipo: 'COMBUSTIVEL', unidadeId: 3, situacao: null })).toBe(
      '?ano=2026&mes=10&tipo=COMBUSTIVEL&unidadeId=3',
    )
    expect(totalGasto({ locacao: 1, aplicativo: 2, combustivel: 3, manutencao: 4 })).toBe(10)
    expect(moduloDaRota('/frota/atestados/3')).toBe('frota')
  })
})

describe('telas da frota', () => {
  it('painel mostra atestados que faltam e gastos do mês', async () => {
    const mes = new Date().getMonth() + 1
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) => {
      if (String(url).includes('/frota/painel'))
        return new Response(
          JSON.stringify({
            ano: 2026,
            mes,
            entregas: [
              { unidadeId: 1, unidade: 'Unidade São Carlos', tipo: 'COMBUSTIVEL', quinzena: 1, referencia: '1ª quinzena', prazo: '2026-12-20', situacao: 'ATRASADO', atestadoId: null },
              { unidadeId: 2, unidade: 'Unidade Tupã', tipo: 'LOCACAO', quinzena: 0, referencia: 'dez', prazo: '2027-01-10', situacao: 'ENVIADO', atestadoId: 9 },
            ],
            meses: Array.from({ length: 12 }, (_, i) => ({
              mes: i + 1,
              gasto: { locacao: i + 1 === mes ? 3200 : 0, aplicativo: 0, combustivel: i + 1 === mes ? 193.45 : 0, manutencao: 0 },
              kmLocacao: 0,
              corridas: 0,
              kmAplicativo: 0,
              litros: 51.04,
            })),
            unidades: [],
            alertas: [{ veiculoId: 4, veiculo: 'Spin - UGS8D62', unidade: 'DIM', alerta: 'Revisão vencida em 01/12/2026' }],
          }),
        )
      return usuario('GESTOR')
    })
    await renderizar(PainelFrotaPage)
    expect(await screen.findByText('Unidade São Carlos')).toBeInTheDocument()
    expect(screen.queryByText('Unidade Tupã')).not.toBeInTheDocument()
    expect(screen.getByText('R$ 3.393,45')).toBeInTheDocument()
    expect(screen.getByText(/Revisão vencida em 01\/12\/2026/)).toBeInTheDocument()
    await fireEvent.click(screen.getByLabelText('Só os que faltam'))
    expect(await screen.findByText('Unidade Tupã')).toBeInTheDocument()
  })

  it('unidade mostra os serviços de que dispõe', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) => {
      if (String(url).endsWith('/frota/unidades'))
        return new Response(
          JSON.stringify([
            { id: 1, unidadeDefensoriaId: 30, nome: 'Unidade São Carlos', sigla: 'UNSC', regional: 'São Carlos', endereco: null, ativa: true, usaVeiculoProprio: false, usaLocacao: true, usaAplicativo: false, usaCombustivel: true, veiculos: 1 },
          ]),
        )
      return usuario('GESTOR')
    })
    await renderizar(UnidadesPage)
    expect(await screen.findByText('Unidade São Carlos')).toBeInTheDocument()
    expect(screen.getByText(/locação 1 · aplicativo 0 · cartão combustível 1/)).toBeInTheDocument()
    expect(await screen.findByRole('button', { name: /Incluir Unidade/ })).toBeInTheDocument()
  })

  it('atestado de combustível: inclui abastecimento e salva', async () => {
    const chamadas: { url: string; metodo: string; corpo: unknown }[] = []
    const atestado = {
      resumo: { id: 5, tipo: 'COMBUSTIVEL', tipoTitulo: '', unidadeId: 1, unidade: 'Unidade São José do Rio Preto', ano: 2026, mes: 10, quinzena: 1, referencia: '1ª quinzena de outubro/2026', prazo: '2026-10-20', situacao: 'RASCUNHO', houveUtilizacao: true, itens: 0, valor: 0, atrasado: false, enviadoEm: null, devolucaoMotivo: null },
      empresaId: 2, empresa: 'Link Card', periodoInicio: '2026-10-01', periodoFim: '2026-10-15', avaliacao: null, ocorrencias: null,
      responsavelNome: null, responsavelCargo: null, enviadoPor: null, veiculos: [], corridas: [], abastecimentos: [], criadoPor: 'x', criadoEm: '2026-10-16T00:00:00Z',
    }
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
      const u = String(url)
      if (init?.method && init.method !== 'GET') chamadas.push({ url: u, metodo: init.method, corpo: init.body ? JSON.parse(String(init.body)) : null })
      if (u.endsWith('/frota/atestados/5')) return new Response(JSON.stringify(atestado))
      if (u.endsWith('/envio')) return new Response(JSON.stringify({ ...atestado, resumo: { ...atestado.resumo, situacao: 'ENVIADO' } }))
      if (u.endsWith('/frota/empresas')) return new Response(JSON.stringify([{ id: 2, servico: 'COMBUSTIVEL', servicoDescricao: '', nome: 'Link Card', cnpj: null, numeroContrato: '031/2024', vigenciaFim: null, ativa: true }]))
      if (u.endsWith('/frota/veiculos'))
        return new Response(JSON.stringify([{ id: 7, propriedade: 'LOCADO', placa: 'URT3A27', marcaModelo: 'Polo Sense', unidadeId: 1, unidade: 'Rio Preto', ativo: true }]))
      return usuario('OPERADOR')
    })
    await renderizar(AtestadoPage, { props: { id: 5 } })
    expect(await screen.findByText('1ª quinzena de outubro/2026')).toBeInTheDocument()
    await fireEvent.click(await screen.findByRole('button', { name: /Incluir abastecimento/ }))
    await fireEvent.update(screen.getByLabelText('Litros *'), '29.35')
    await fireEvent.update(screen.getByLabelText('R$ *'), '111.24')
    await fireEvent.update(screen.getByLabelText('Quem atesta (nome) *'), 'Silvia')
    await fireEvent.click(screen.getByRole('button', { name: /Salvar/ }))
    await waitFor(() => expect(chamadas.some((c) => c.metodo === 'PUT')).toBe(true))
    const put = chamadas.find((c) => c.metodo === 'PUT')!.corpo as { abastecimentos: { veiculoId: number; litros: number; valor: number }[]; responsavelNome: string }
    expect(put.abastecimentos[0]).toMatchObject({ veiculoId: 7, litros: 29.35, valor: 111.24 })
    expect(put.responsavelNome).toBe('Silvia')
    expect(await screen.findByText(/Atestado salvo/)).toBeInTheDocument()
  })
})
