import { screen } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar, usuarioTeste } from '../../test/renderizar'
import ExclusoesPage from './ExclusoesPage.vue'

const ref = (id: number, codigo: string) => ({ id, codigo, descricao: `DESC ${codigo}` })
const exclusao = {
  lancamento: {
    id: 9,
    unidadeGestora: ref(1, '420101'),
    exercicio: 2026,
    competencia: 10,
    dataCredito: '2026-10-05',
    natureza: ref(1, '1122.01.11'),
    fonte: ref(2, '002.001.055'),
    valor: 321,
    tipoDocumento: 'DEPOSITO',
    numeroDocumento: 'DOC-EX',
    historico: null,
    origem: 'MANUAL',
    situacao: 'EXCLUIDA',
    estornadoEm: null,
    estornadoPor: null,
    motivoEstorno: null,
    criadoEm: '2026-10-05T10:00:00Z',
    criadoPor: 'op',
  },
  situacaoAnterior: 'REGISTRADA',
  excluidoEm: '2026-12-14T10:00:00Z',
  excluidoPor: 'admin.teste',
  motivo: 'Lançamento de teste',
}

describe('ExclusoesPage', () => {
  afterEach(() => vi.restoreAllMocks())

  it('mostra os lançamentos excluídos com motivo e usuário', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) => {
      const u = String(url)
      if (u === '/api/v1/usuario-atual') return new Response(JSON.stringify(usuarioTeste('ADMINISTRADOR', 'adm')))
      if (u.startsWith('/api/v1/arrecadacoes/exclusoes')) {
        return new Response(JSON.stringify({ itens: [exclusao], total: 1, pagina: 0, tamanho: 20 }))
      }
      return new Response('[]')
    })
    await renderizar(ExclusoesPage, { rota: '/receitas/exclusoes' })

    expect(await screen.findByText('Lançamento de teste')).toBeInTheDocument()
    expect(screen.getByText('admin.teste')).toBeInTheDocument()
    expect(screen.getByText('Depósito DOC-EX')).toBeInTheDocument()
    expect(screen.getByText('Registrada')).toBeInTheDocument()
    expect(screen.getByText('1 lançamento(s) excluído(s)')).toBeInTheDocument()
  })

  it('avisa quem não é administrador', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) => {
      const u = String(url)
      if (u === '/api/v1/usuario-atual') return new Response(JSON.stringify(usuarioTeste('GESTOR', 'g')))
      return new Response('{}', { status: 403 })
    })
    await renderizar(ExclusoesPage, { rota: '/receitas/exclusoes' })
    expect(await screen.findByText(/Só o perfil Administrador/)).toBeInTheDocument()
  })
})
