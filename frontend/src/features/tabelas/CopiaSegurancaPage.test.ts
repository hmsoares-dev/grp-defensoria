import { fireEvent, screen, waitFor } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar } from '../../test/renderizar'
import CopiaSegurancaPage from './CopiaSegurancaPage.vue'

const boa = {
  id: 2, iniciadaEm: '2026-12-28T21:00:00Z', terminadaEm: '2026-12-28T21:00:09Z', automatica: true, solicitadaPor: 'sistema',
  arquivo: 'C:\\copias\\grp-1.dump', tamanho: 16694710, erro: null, segundoArquivo: null, erroSegunda: null, apagadaEm: null, disponivel: true,
}
const situacao = { ativa: true, automatica: true, horario: 18, pasta: 'C:\\copias', segundaPasta: null, avisos: [] as string[], copias: [boa] }

function simular(corpo: unknown, resposta: unknown = boa) {
  return vi.spyOn(globalThis, 'fetch').mockImplementation(async (_u, init) => new Response(JSON.stringify(init?.method === 'POST' ? resposta : corpo)))
}

describe('CopiaSegurancaPage', () => {
  afterEach(() => vi.restoreAllMocks())

  it('mostra que está tudo certo e faz uma cópia na hora', async () => {
    const fetch = simular(situacao)
    await renderizar(CopiaSegurancaPage)
    expect(await screen.findByText(/Tudo certo\. Última cópia/)).toBeInTheDocument()
    expect(screen.getByText('Feita e conferida')).toBeInTheDocument()
    expect(screen.getByText('15,9 MB')).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: 'Fazer cópia agora' }))
    await waitFor(() => expect(fetch.mock.calls.some(([u, i]) => i?.method === 'POST' && String(u) === '/api/v1/copias-seguranca')).toBe(true))
  })

  it('mostra o aviso e o motivo da falha', async () => {
    const falha = { ...boa, id: 3, arquivo: null, tamanho: null, erro: 'disco cheio', disponivel: false }
    simular({ ...situacao, avisos: ['A cópia falhou.'], copias: [falha, boa] })
    await renderizar(CopiaSegurancaPage)
    expect(await screen.findByText('A cópia falhou.')).toBeInTheDocument()
    expect(screen.getByText('disco cheio')).toBeInTheDocument()
    expect(screen.queryByText(/Tudo certo/)).not.toBeInTheDocument()
  })

  it('explica quando a cópia não é feita pelo GRP', async () => {
    simular({ ...situacao, ativa: false, copias: [] })
    await renderizar(CopiaSegurancaPage)
    expect(await screen.findByText(/a cópia não é feita pelo GRP/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Fazer cópia agora' })).not.toBeInTheDocument()
  })

  it('escolhe a pasta da segunda cópia navegando pelos discos', async () => {
    const fetch = vi.spyOn(globalThis, 'fetch').mockImplementation(async (u, init) => {
      const url = String(u)
      if (init?.method === 'PUT') return new Response(JSON.stringify(situacao))
      if (url.includes('/pastas?')) return new Response(JSON.stringify({ caminho: 'E:\\', acima: null, pastas: [] }))
      if (url.endsWith('/pastas')) return new Response(JSON.stringify({ caminho: null, acima: null, pastas: [{ nome: 'Disco E:', caminho: 'E:\\' }] }))
      return new Response(JSON.stringify(situacao))
    })
    await renderizar(CopiaSegurancaPage)
    await fireEvent.click(await screen.findByRole('button', { name: 'Escolher onde gravar a segunda cópia' }))
    await fireEvent.click(await screen.findByText('Disco E:'))
    const campo = await screen.findByLabelText(/Pasta escolhida/)
    await waitFor(() => expect(campo).toHaveValue('E:\\'))
    await fireEvent.update(campo, 'E:\\copias')
    await fireEvent.click(screen.getByRole('button', { name: 'Gravar aqui' }))
    await waitFor(() => {
      const envio = fetch.mock.calls.find(([, i]) => i?.method === 'PUT')
      expect(JSON.parse(String(envio?.[1]?.body))).toEqual({ qual: 'SEGUNDA', pasta: 'E:\\copias' })
    })
  })
})
