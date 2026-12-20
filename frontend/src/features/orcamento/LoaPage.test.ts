import { fireEvent, screen, waitFor } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar, usuarioTeste } from '../../test/renderizar'
import LoaPage from './LoaPage.vue'

const ref = (id: number, codigo: string, descricao = `DESC ${codigo}`) => ({ id, codigo, descricao })
const loa = (situacao: 'EM_ELABORACAO' | 'PUBLICADA') => ({
  id: 1,
  exercicio: 2027,
  numeroLei: '18.123',
  dataLei: '2026-12-20',
  dataPublicacao: '2026-12-21',
  observacao: null,
  situacao,
  publicadaEm: null,
  publicadaPor: situacao === 'PUBLICADA' ? 'admin' : null,
  quantidadeDotacoes: 1,
  despesaFixada: 50000,
  criadoEm: '2026-12-17T10:00:00Z',
  criadoPor: 'gestor',
})
const dotacao = {
  id: 7,
  unidadeGestora: ref(3, '420031', 'EDEPE'),
  programaTrabalho: '03.128.4801.5801',
  funcao: ref(1, '03'),
  subfuncao: ref(2, '128'),
  programa: ref(3, '4801'),
  acao: ref(4, '5801', 'Formação de defensores'),
  natureza: ref(5, '3.3.90.39', 'OUTROS SERVIÇOS DE TERCEIROS - PESSOA JURÍDICA'),
  fonte: ref(1, '001.001.001'),
  valor: 50000,
  criadoEm: '2026-12-17T10:00:00Z',
  criadoPor: 'gestor',
  alteradoEm: null,
  alteradoPor: null,
}
const resumo = {
  exercicio: 2027,
  receitaEstimada: 60000,
  despesaFixada: 50000,
  diferenca: 10000,
  porUnidade: [{ codigo: '420031', descricao: 'EDEPE', receitaEstimada: 60000, despesaFixada: 50000, diferenca: 10000 }],
  porFonte: [],
  receitas: [],
}

function api(situacao: 'EM_ELABORACAO' | 'PUBLICADA') {
  return vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) => {
    const u = String(url)
    if (u.endsWith('/usuario-atual')) return new Response(JSON.stringify(usuarioTeste('ADMINISTRADOR', 'admin')))
    if (u.endsWith('/loas/2027')) return new Response(JSON.stringify(loa(situacao)))
    if (u.includes('/resumo')) return new Response(JSON.stringify(resumo))
    if (u.includes('/dotacoes')) return new Response(JSON.stringify({ itens: [dotacao], total: 50000 }))
    return new Response('[]')
  })
}

describe('LoaPage', () => {
  afterEach(() => vi.restoreAllMocks())

  it('mostra dados da lei, totais e a despesa fixada, com ações enquanto em elaboração', async () => {
    api('EM_ELABORACAO')
    await renderizar(LoaPage, { props: { exercicio: 2027 } })

    expect(await screen.findByText('03.128.4801.5801')).toBeInTheDocument()
    expect(screen.getByText('Lei nº 18.123')).toBeInTheDocument()
    expect(screen.getByText('Em elaboração')).toBeInTheDocument()
    expect(screen.getByText(/60\.000,00/)).toBeInTheDocument()
    expect(screen.getByText(/10\.000,00/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /Adicionar dotação/ })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /Publicar LOA/ })).toBeInTheDocument()
    expect(await screen.findByRole('link', { name: /Importar do PDF/ })).toBeInTheDocument()
    expect(screen.getByRole('tab', { name: /Arquivos da LOA/ })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Excluir 03.128.4801.5801' })).toBeInTheDocument()
  })

  it('LOA publicada fica só para consulta', async () => {
    api('PUBLICADA')
    await renderizar(LoaPage, { props: { exercicio: 2027 } })

    expect(await screen.findByText('03.128.4801.5801')).toBeInTheDocument()
    expect(screen.getByText('Publicada')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Adicionar dotação/ })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Publicar LOA/ })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Excluir 03.128.4801.5801' })).not.toBeInTheDocument()
  })

  it('aba Resumo mostra receita x despesa por UG', async () => {
    api('EM_ELABORACAO')
    await renderizar(LoaPage, { props: { exercicio: 2027 } })
    await screen.findByText('03.128.4801.5801')
    await fireEvent.click(screen.getByRole('tab', { name: /Resumo/ }))
    await waitFor(() => expect(screen.getByText('Por Unidade Gestora')).toBeInTheDocument())
    expect(screen.getByText('420031')).toBeInTheDocument()
  })
})
