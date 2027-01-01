import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar, usuarioTeste } from '../../test/renderizar'
import { MODULOS } from '../inicio/modulos'
import TabelaSimplesPage from './TabelaSimplesPage.vue'

const modulos = [{ id: 1, tipo: 'MODULO', codigo: null, descricao: 'Contrato', moduloId: null, ativo: true }]
const status = [
  { id: 10, tipo: 'STATUS', codigo: null, descricao: 'Em execução', moduloId: 1, ativo: true },
  { id: 11, tipo: 'STATUS', codigo: 'X', descricao: 'Rescindido', moduloId: 1, ativo: false },
]

function simularApi(perfil: string, chamadas: { url: string; metodo: string; corpo: unknown }[] = []) {
  vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
    const u = String(url)
    const metodo = init?.method ?? 'GET'
    chamadas.push({ url: u, metodo, corpo: init?.body ? JSON.parse(String(init.body)) : null })
    if (u.endsWith('/usuario-atual')) {
      return new Response(JSON.stringify(usuarioTeste(perfil, 'u')))
    }
    if (u.includes('tipo=MODULO')) return new Response(JSON.stringify(modulos))
    if (u.includes('tipo=STATUS')) return new Response(JSON.stringify(status))
    if (metodo === 'POST') return new Response(JSON.stringify({ ...status[0], id: 12 }), { status: 201 })
    return new Response('[]')
  })
}

describe('TabelaSimplesPage', () => {
  afterEach(() => vi.restoreAllMocks())

  it('lista status com o módulo e marca os inativos', async () => {
    simularApi('ADMINISTRADOR')
    await renderizar(TabelaSimplesPage, { props: { tipo: 'STATUS' } })
    expect(await screen.findByText('Em execução')).toBeInTheDocument()
    expect(screen.getByText('Inativo')).toBeInTheDocument()
    await waitFor(() => expect(screen.getAllByText('Contrato').length).toBe(2))
    expect(screen.getByText('2 de 2 registros')).toBeInTheDocument()
  })

  it('Administrador inclui um item; status sem módulo é recusado na tela', async () => {
    const chamadas: { url: string; metodo: string; corpo: unknown }[] = []
    simularApi('ADMINISTRADOR', chamadas)
    await renderizar(TabelaSimplesPage, { props: { tipo: 'STATUS' } })
    await fireEvent.click(await screen.findByRole('button', { name: /Adicionar/ }))
    const dialogo = await screen.findByRole('dialog', { name: /Adicionar status/ })
    await fireEvent.update(within(dialogo).getByLabelText('Descrição *'), 'Suspenso')
    await fireEvent.click(within(dialogo).getByRole('button', { name: 'Salvar' }))
    expect(await within(dialogo).findByText('Informe o módulo.')).toBeInTheDocument()
    expect(chamadas.some((c) => c.metodo === 'POST')).toBe(false)
  })

  it('a tabela de módulos explica que não é a lista de módulos do GRP', async () => {
    simularApi('ADMINISTRADOR')
    await renderizar(TabelaSimplesPage, { props: { tipo: 'MODULO' } })
    expect(await screen.findByRole('heading', { name: 'Módulos para status e vigência' })).toBeInTheDocument()
    expect(screen.getByText(/Não é a lista de módulos do GRP/)).toBeInTheDocument()
  })

  it('Gestor só consulta (sem Adicionar e sem Alterar)', async () => {
    simularApi('GESTOR')
    await renderizar(TabelaSimplesPage, { props: { tipo: 'STATUS' } })
    expect(await screen.findByText('Em execução')).toBeInTheDocument()
    await waitFor(() => expect(screen.queryByRole('button', { name: /Adicionar/ })).not.toBeInTheDocument())
    expect(screen.queryByRole('button', { name: /Alterar/ })).not.toBeInTheDocument()
  })
})

describe('menu do módulo Tabelas', () => {
  it('reúne as tabelas que estavam nos outros módulos', () => {
    const tabelas = MODULOS.tabelas.secoes.flatMap((s) => s.itens.map((i) => i.para))
    expect(tabelas).toEqual(
      expect.arrayContaining([
        '/tabelas/naturezas-receita',
        '/tabelas/fontes-recurso',
        '/tabelas/naturezas-despesa',
        '/tabelas/centros-custo',
        '/tabelas/plano-contas',
        '/tabelas/filtros-receita',
        '/tabelas/status',
      ]),
    )
    const outros = (['receita', 'orcamento', 'contratos'] as const).flatMap((m) =>
      MODULOS[m].secoes.flatMap((s) => s.itens.map((i) => i.para)),
    )
    expect(outros.filter((p) => p.startsWith('/tabelas/'))).toEqual([])
    expect(outros).not.toContain('/cadastros/naturezas')
    const ids = MODULOS.tabelas.secoes.flatMap((s) => s.itens.map((i) => i.id))
    expect(new Set(ids).size).toBe(ids.length)
  })
})
