import { fireEvent, screen, waitFor } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar } from '../../test/renderizar'
import AbaAnexos from './AbaAnexos.vue'

const anexo = {
  id: 77,
  titulo: 'Contrato assinado',
  tipoAnexo: { id: 1, descricao: 'Contrato assinado' },
  nomeArquivo: 'contrato.pdf',
  tipoConteudo: 'application/pdf',
  tamanho: 2048,
  ativo: true,
  criadoEm: '2026-12-18T10:00:00Z',
  criadoPor: 'maria',
  desativadoEm: null,
  desativadoPor: null,
}

describe('AbaAnexos', () => {
  afterEach(() => vi.restoreAllMocks())

  it('edita o título de um anexo já incluído', async () => {
    const puts: { url: string; corpo: unknown }[] = []
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
      const u = String(url)
      if (init?.method === 'PUT') {
        puts.push({ url: u, corpo: JSON.parse(String(init.body)) })
        return new Response(JSON.stringify({ ...anexo, titulo: 'Contrato 7/2026 assinado' }))
      }
      if (u.startsWith('/api/v1/usuario')) return new Response(JSON.stringify({ login: 'op', nome: 'Op', perfis: ['OPERADOR'] }))
      if (u.endsWith('/anexos')) return new Response(JSON.stringify([anexo]))
      return new Response('[]')
    })
    await renderizar(AbaAnexos, { props: { contratoId: 5 } })

    await fireEvent.click(await screen.findByRole('button', { name: /Editar título/ }))
    const dialogo = await screen.findByRole('dialog', { name: /Editar título do anexo/ })
    const campo = dialogo.querySelector('input')!
    await fireEvent.update(campo, '  ')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))
    expect(await screen.findByText('Informe o título')).toBeInTheDocument()

    await fireEvent.update(campo, ' Contrato 7/2026 assinado ')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))
    await waitFor(() => expect(puts).toEqual([{ url: '/api/v1/anexos/77', corpo: { titulo: 'Contrato 7/2026 assinado' } }]))
    expect(screen.queryByRole('button', { name: /Desativar/ })).not.toBeInTheDocument()
  })
})
