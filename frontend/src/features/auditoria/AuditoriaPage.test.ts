import { fireEvent, screen } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar, usuarioTeste } from '../../test/renderizar'
import { diasAtras, filtroVazio, parametros } from './auditoria'
import AuditoriaPage from './AuditoriaPage.vue'

const filtros = {
  modulos: [
    { codigo: 'receita', nome: 'Receita' },
    { codigo: 'perfis', nome: 'Perfis de acesso' },
  ],
  tipos: [
    { codigo: 'ESTORNO', nome: 'Estorno' },
    { codigo: 'ACESSO', nome: 'Mudança de perfil ou acesso' },
  ],
  usuarios: ['admin.teste', 'operador.teste'],
}

const estorno = {
  id: 10,
  ocorridoEm: '2026-12-20T13:00:00Z',
  usuario: 'operador.teste',
  modulo: 'receita',
  moduloNome: 'Receita',
  tipo: 'ESTORNO',
  tipoNome: 'Estorno',
  objeto: 'Receita arrecadada',
  tabela: 'receita.arrecadacao',
  registroId: '7',
  descricao: 'Receita arrecadada nº 7 (DOC-1)',
  motivo: 'Lançado em duplicidade',
  alteracoes: [{ campo: 'Situação', antes: 'REGISTRADA', depois: 'ESTORNADA' }],
  origem: 'GRP',
}

const perfil = {
  ...estorno,
  id: 11,
  usuario: 'admin.teste',
  modulo: 'perfis',
  moduloNome: 'Perfis de acesso',
  tipo: 'ACESSO',
  tipoNome: 'Mudança de perfil ou acesso',
  objeto: 'Usuário',
  tabela: 'comum.usuario_perfil',
  descricao: 'Usuário maria (Maria) alterado',
  motivo: null,
  alteracoes: [{ campo: 'Perfis', antes: 'Consulta', depois: 'Consulta, Gestor' }],
}

function api(perfilDoUsuario: string, chamadas: string[] = []) {
  return vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) => {
    const u = String(url)
    chamadas.push(u)
    if (u === '/api/v1/usuario-atual') return new Response(JSON.stringify(usuarioTeste(perfilDoUsuario, 'ci')))
    if (u === '/api/v1/auditoria/filtros') return new Response(JSON.stringify(filtros))
    if (u.startsWith('/api/v1/auditoria/eventos')) {
      return new Response(JSON.stringify({ itens: [estorno, perfil], total: 2, pagina: 0, tamanho: 50 }))
    }
    return new Response('{}', { status: 404 })
  })
}

describe('AuditoriaPage', () => {
  afterEach(() => vi.restoreAllMocks())

  it('mostra os eventos com usuário, tipo e motivo, e abre os campos alterados', async () => {
    const chamadas: string[] = []
    api('AUDITORIA', chamadas)
    await renderizar(AuditoriaPage, { rota: '/auditoria' })

    expect(await screen.findByText('Receita arrecadada nº 7 (DOC-1)')).toBeInTheDocument()
    expect(screen.getByText('Lançado em duplicidade')).toBeInTheDocument()
    expect(screen.getByText('Usuário maria (Maria) alterado')).toBeInTheDocument()
    expect(screen.getByText('2 evento(s) encontrado(s)')).toBeInTheDocument()
    // por padrão, os últimos 30 dias
    expect(chamadas.some((c) => c.includes(`de=${diasAtras(30)}`))).toBe(true)

    expect(screen.queryByText('Consulta, Gestor')).not.toBeInTheDocument()
    await fireEvent.click(screen.getAllByRole('button', { name: 'Ver os campos alterados' })[1]!)
    expect(await screen.findByText('Consulta, Gestor')).toBeInTheDocument()
    expect(screen.getByText('Perfis')).toBeInTheDocument()
  })

  it('avisa quem não tem acesso à auditoria', async () => {
    api('GESTOR')
    await renderizar(AuditoriaPage, { rota: '/auditoria' })
    expect(await screen.findByText(/Seu perfil não tem acesso ao Painel de Auditoria/)).toBeInTheDocument()
  })

  it('monta os parâmetros da consulta com os filtros', () => {
    const p = parametros({
      ...filtroVazio(),
      usuario: ' maria ',
      de: '2026-12-01',
      ate: '2026-12-20',
      modulos: ['receita', 'perfis'],
      tipos: ['ESTORNO'],
      texto: 'duplicidade',
    })
    expect(p.toString()).toBe('usuario=maria&de=2026-12-01&ate=2026-12-20&modulo=receita&modulo=perfis&tipo=ESTORNO&texto=duplicidade')
    expect(parametros(filtroVazio()).toString()).toBe('')
  })

  it('calcula datas do período no horário local', () => {
    expect(diasAtras(0, new Date(2026, 11, 21, 23, 50))).toBe('2026-12-21')
    expect(diasAtras(30, new Date(2026, 11, 21))).toBe('2026-11-21')
  })
})
