import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar } from '../../test/renderizar'
import InicioPage from './InicioPage.vue'
import type { UsuarioAtual } from './usuario'
import { moduloDaRota } from './modulos'

const gestor: UsuarioAtual = {
  login: 'maria.silva',
  perfis: ['Gestor'],
  modulos: [
    { chave: 'receita', nome: 'Receita' },
    { chave: 'orcamento', nome: 'Orçamento' },
  ],
  acessos: { receita: 'COMPLETO', orcamento: 'COMPLETO' },
  simulacao: null,
  telaInicial: { personalizada: false, cartoes: [], atalhos: [] },
}

const comparativo = {
  exercicio: 2026,
  ate: '2026-12-17',
  linhas: [],
  totalPrevistoInicial: 1000,
  totalPrevistoAtualizado: 1000,
  totalRealizado: 250,
  totalDiferenca: -750,
  percentualRealizado: 25,
  totalBruto: 250, totalRestituicoes: 0, totalDeducoes: 0, totalTransferencias: 0,
}

function api(usuario: UsuarioAtual) {
  const chamadas: { url: string; metodo: string; corpo: unknown }[] = []
  vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
    const u = String(url)
    const metodo = init?.method ?? 'GET'
    chamadas.push({ url: u, metodo, corpo: init?.body ? JSON.parse(String(init.body)) : null })
    if (u.endsWith('/usuario-atual/tela-inicial')) {
      const tela = JSON.parse(String(init!.body))
      return new Response(JSON.stringify({ ...usuario, telaInicial: { personalizada: true, ...tela } }))
    }
    if (u.endsWith('/usuario-atual')) return new Response(JSON.stringify(usuario))
    if (u.includes('/comparativo?')) return new Response(JSON.stringify(comparativo))
    if (u.includes('/arrecadacoes')) return new Response(JSON.stringify({ itens: [], total: 0, pagina: 0, tamanho: 20, totalValor: 0 }))
    return new Response('[]')
  })
  return chamadas
}

describe('InicioPage', () => {
  afterEach(() => vi.restoreAllMocks())

  it('mostra os módulos do perfil e a tela padrão para quem não personalizou', async () => {
    api(gestor)
    await renderizar(InicioPage)

    const modulos = await screen.findByRole('region', { name: 'Seus módulos' })
    expect(within(modulos).getByRole('link', { name: /Receita/ })).toHaveAttribute('href', '/receita')
    expect(within(modulos).getByRole('link', { name: /Orçamento/ })).toHaveAttribute('href', '/orcamento/loa')
    expect(screen.getByText(/Perfil: Gestor/)).toBeInTheDocument()

    expect(screen.getByRole('link', { name: /Nova receita/ })).toHaveAttribute('href', '/receitas/nova')
    expect(screen.getByRole('heading', { name: 'Previsto x realizado' })).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'LOA do exercício' })).toBeInTheDocument()
    expect(await screen.findByText('25% realizado')).toBeInTheDocument()
  })

  it('não mostra o que é de módulo sem acesso', async () => {
    api({ ...gestor, perfis: ['Operador'], modulos: [{ chave: 'receita', nome: 'Receita' }], acessos: { receita: 'EDICAO' } })
    await renderizar(InicioPage)

    const modulos = await screen.findByRole('region', { name: 'Seus módulos' })
    expect(within(modulos).queryByRole('link', { name: /Orçamento/ })).not.toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'LOA do exercício' })).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /^LOA/ })).not.toBeInTheDocument()
  })

  it('desafixa uma informação e salva na hora', async () => {
    const chamadas = api(gestor)
    await renderizar(InicioPage)

    await fireEvent.click(await screen.findByRole('button', { name: 'Desafixar LOA do exercício' }))

    await waitFor(() => expect(chamadas.some((c) => c.metodo === 'PUT')).toBe(true))
    const put = chamadas.find((c) => c.metodo === 'PUT')!
    expect(put.corpo).toEqual({
      cartoes: ['receita.previsto-realizado', 'receita.ultimas-receitas'],
      atalhos: ['receita.nova-receita', 'receita.receitas', 'orcamento.loa'],
    })
    await waitFor(() => expect(screen.queryByRole('heading', { name: 'LOA do exercício' })).not.toBeInTheDocument())
  })

  it('personaliza: fixa uma informação nova, reordena e salva', async () => {
    const chamadas = api({
      ...gestor,
      telaInicial: { personalizada: true, cartoes: ['receita.previsto-realizado'], atalhos: [] },
    })
    await renderizar(InicioPage)

    expect(await screen.findByText(/Nenhum atalho fixado/)).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: 'Personalizar' }))

    await fireEvent.click(await screen.findByRole('checkbox', { name: 'Fixar Meses abertos e fechados' }))
    await fireEvent.click(screen.getByRole('button', { name: 'Subir Meses abertos e fechados' }))
    await fireEvent.click(screen.getByRole('tab', { name: /Atalhos/ }))
    await fireEvent.click(await screen.findByRole('checkbox', { name: 'Fixar Fechamento de meses' }))
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))

    await waitFor(() => expect(chamadas.some((c) => c.metodo === 'PUT')).toBe(true))
    expect(chamadas.find((c) => c.metodo === 'PUT')!.corpo).toEqual({
      cartoes: ['receita.meses', 'receita.previsto-realizado'],
      atalhos: ['receita.fechamento'],
    })
    expect(await screen.findByRole('link', { name: /Fechamento de meses/ })).toHaveAttribute(
      'href',
      '/cadastros/fechamento-meses',
    )
  })
})

describe('moduloDaRota', () => {
  it('identifica o módulo de cada tela', () => {
    expect(moduloDaRota('/')).toBeNull()
    expect(moduloDaRota('/receita')).toBe('receita')
    expect(moduloDaRota('/receitas/nova')).toBe('receita')
    expect(moduloDaRota('/cadastros/fontes')).toBe('receita')
    expect(moduloDaRota('/orcamento/loa/2027')).toBe('orcamento')
    expect(moduloDaRota('/orcamentos')).toBeNull()
  })
})
