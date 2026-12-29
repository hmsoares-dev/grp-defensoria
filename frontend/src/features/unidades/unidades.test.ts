import { fireEvent, screen, waitFor } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar, usuarioTeste } from '../../test/renderizar'
import { moduloDaRota, telasDoModulo } from '../inicio/modulos'
import UnidadePage from './UnidadePage.vue'
import { dadosDaUnidade, dentroDe, type DetalheUnidade, opcoesRegional, opcoesUnidade, type Unidade } from './unidades'
import UnidadesPage from './UnidadesPage.vue'

afterEach(() => vi.restoreAllMocks())

function unidade(id: number, nome: string, extra: Partial<Unidade> = {}): Unidade {
  return {
    id, codigo: `U${id}`, regional: false, nome, sigla: null, tipo: 'UNIDADE', tipoNome: 'Unidade', regionalId: null, regionalNome: null,
    superiorId: null, superiorNome: null, cep: null, logradouro: null, numero: null, complemento: null, bairro: null, municipio: null, uf: 'SP',
    endereco: null, enderecoCompleto: false, observacao: null, situacao: 'EM_USO', noPortal: true, mudancaMarcada: null, ...extra,
  }
}
const REGIONAL = unidade(1, 'Regional Campinas', { regional: true, tipo: null, tipoNome: null })
const CAMPINAS = unidade(2, 'Unidade Campinas', { regionalId: 1, regionalNome: 'Regional Campinas', endereco: 'Rua A, 10 - Centro - Campinas/SP - CEP 13010-111', enderecoCompleto: true })
const POSTO = unidade(3, 'Unidade Campinas - Fórum', { superiorId: 2, superiorNome: 'Unidade Campinas', regionalId: 1, regionalNome: 'Regional Campinas' })
const SANTOS = unidade(4, 'Unidade Santos')
const ANTIGA = unidade(5, 'Unidade Antiga', { situacao: 'ENCERRADA' })
const LISTA = [REGIONAL, CAMPINAS, POSTO, SANTOS, ANTIGA]

function api(perfil: string, detalhe?: DetalheUnidade) {
  const enviados: { url: string; metodo: string; corpo: Record<string, unknown> }[] = []
  vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
    const u = String(url)
    if (init?.method && init.method !== 'GET') {
      enviados.push({ url: u, metodo: init.method, corpo: JSON.parse(String(init.body ?? '{}')) })
      return new Response(null, { status: 204 })
    }
    if (u.endsWith('/usuario-atual')) return new Response(JSON.stringify(usuarioTeste(perfil)))
    if (u.endsWith('/unidades')) return new Response(JSON.stringify(LISTA))
    if (/\/unidades\/\d+$/.test(u)) return new Response(JSON.stringify(detalhe))
    return new Response(JSON.stringify({ podeAlterar: false, listas: [] }))
  })
  return enviados
}

describe('cadastro de Unidades', () => {
  it('é um módulo à parte, fora de Tabelas', () => {
    expect(moduloDaRota('/unidades/7')).toBe('unidades')
    expect(telasDoModulo('unidades').map((t) => t.para)).toEqual(['/unidades', '/unidades/regionais'])
    expect(telasDoModulo('tabelas').some((t) => t.rotulo === 'Unidades da Defensoria')).toBe(false)
  })

  it('opções separam Unidade de Regional e mantêm a já escolhida, mesmo encerrada', () => {
    expect(opcoesUnidade(LISTA).map((o) => o.value)).toEqual([2, 3, 4])
    expect(opcoesUnidade(LISTA, 5).map((o) => o.value)).toEqual([2, 3, 4, 5])
    expect(opcoesRegional(LISTA).map((o) => o.value)).toEqual([1])
  })

  it('sabe o que fica dentro e não grava a Regional herdada', () => {
    expect(dentroDe(LISTA, 2).map((u) => u.id)).toEqual([3])
    expect(dadosDaUnidade(POSTO, '2026-12-28').regionalId).toBeNull()
    expect(dadosDaUnidade(CAMPINAS, '2026-12-28').regionalId).toBe(1)
  })
})

describe('telas de Unidades', () => {
  it('lista as em uso e grava a Regional de várias de uma vez', async () => {
    const enviados = api('GESTOR')
    await renderizar(UnidadesPage)
    expect(await screen.findByText('Unidade Santos')).toBeInTheDocument()
    expect(screen.queryByText('Unidade Antiga')).not.toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: /1 sem Regional/ }))
    await waitFor(() => expect(screen.queryByText('Unidade Campinas')).not.toBeInTheDocument())
    await fireEvent.click(screen.getByRole('checkbox', { name: 'Marcar Unidade Santos' }))
    await fireEvent.click(screen.getAllByRole('combobox', { name: 'Regional' }).at(-1)!)
    await fireEvent.click(await screen.findByRole('option', { name: 'Regional Campinas' }))
    await fireEvent.click(screen.getByRole('button', { name: 'Gravar a Regional' }))
    await waitFor(() => expect(enviados).toEqual([{ url: '/api/v1/unidades/regional', metodo: 'POST', corpo: { ids: [4], regionalId: 1 } }]))
  })

  const detalhe: DetalheUnidade = {
    unidade: CAMPINAS,
    inicio: '2024-05-02',
    fim: null,
    periodos: [
      { id: 2, inicio: '2024-05-02', fim: null, motivo: 'Mudou de prédio', motivoFim: null, nome: 'Unidade Campinas', sigla: null, tipoNome: 'Unidade', regionalNome: 'Regional Campinas', superiorNome: null, endereco: CAMPINAS.endereco, observacao: null, criadoPor: 'ana', criadoEm: '2024-05-02T12:00:00Z' },
      { id: 1, inicio: '2000-01-01', fim: '2024-05-01', motivo: 'Lista inicial', motivoFim: null, nome: 'Unidade Campinas', sigla: null, tipoNome: 'Unidade', regionalNome: null, superiorNome: null, endereco: 'Rua Velha, 1', observacao: null, criadoPor: 'migracao', criadoEm: '2024-01-01T12:00:00Z' },
    ],
    usos: {
      imoveis: [{ id: 9, nome: 'Prédio Centro', endereco: 'Rua A, 10', tipo: 'Alugado', ativo: true }],
      responsaveis: [{ contratoId: 8, contrato: '12/2026', objeto: 'Limpeza', nome: 'Maria Gestora', papel: 'GESTOR', substituto: false, inicio: '2026-01-02', fim: null, vigente: true }],
      verFrota: false,
      frota: null,
    },
    versao: 'UnidadeDefensoria:2:0',
  }

  it('página mostra o que fica dentro, onde é usada e o endereço antigo no histórico', async () => {
    api('CONSULTA', detalhe)
    await renderizar(UnidadePage, { props: { id: 2 } })
    expect(await screen.findByText('Unidade Campinas - Fórum')).toBeInTheDocument()
    expect(screen.getByText('Prédio Centro')).toBeInTheDocument()
    expect(screen.getByText('Maria Gestora')).toBeInTheDocument()
    expect(screen.getByText('Rua Velha, 1')).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Frota' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Alterar/ })).not.toBeInTheDocument()
  })

  it('mudança pede data e motivo e abre período novo; correção não', async () => {
    const enviados = api('GESTOR', detalhe)
    await renderizar(UnidadePage, { props: { id: 2 } })
    await fireEvent.click(await screen.findByRole('button', { name: /Alterar/ }))
    expect(screen.queryByLabelText('Motivo *')).not.toBeInTheDocument()
    await fireEvent.click(screen.getByRole('radio', { name: /mudou a partir de uma data/ }))
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))
    expect(await screen.findByText('Informe a data e o motivo.')).toBeInTheDocument()
    await fireEvent.update(screen.getByLabelText('Motivo *'), 'Novo prédio')
    await fireEvent.update(screen.getByLabelText('Mudou em *'), '2026-06-01')
    await fireEvent.update(screen.getByLabelText('Número'), '500')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))
    await waitFor(() => expect(enviados).toHaveLength(1))
    expect(enviados[0]).toMatchObject({ url: '/api/v1/unidades/2/mudanca', metodo: 'PUT', corpo: { inicio: '2026-06-01', motivo: 'Novo prédio', numero: '500', regionalId: 1 } })
  })
})
