import { fireEvent, screen, waitFor } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar, respostaAdministrador } from '../../test/renderizar'
import TabelaClassificacaoDespesa from './TabelaClassificacaoDespesa.vue'

describe('TabelaClassificacaoDespesa', () => {
  afterEach(() => vi.restoreAllMocks())

  it('lista programas e valida o código antes de incluir', async () => {
    const fetch = vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
      const admin = respostaAdministrador(url)
      if (admin) return admin
      if (init?.method === 'POST') {
        return new Response(JSON.stringify({ id: 9, tipo: 'PROGRAMA', codigo: '4801', descricao: 'Novo', ativa: true }), {
          status: 201,
        })
      }
      expect(String(url)).toContain('tipo=PROGRAMA')
      return new Response(JSON.stringify([{ id: 1, tipo: 'PROGRAMA', codigo: '4800', descricao: 'Assistência jurídica', ativa: true }]))
    })
    await renderizar(TabelaClassificacaoDespesa, { props: { tipo: 'PROGRAMA' } })

    expect(await screen.findByText('4800')).toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'Programas' })).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('button', { name: /Adicionar/ }))
    await fireEvent.update(await screen.findByLabelText('Código *'), '48')
    await fireEvent.update(screen.getByLabelText('Descrição *'), 'Novo')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))
    expect(await screen.findByText('Use o formato 0000')).toBeInTheDocument()

    await fireEvent.update(screen.getByLabelText('Código *'), '4801')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))
    await waitFor(() => expect(screen.getByText('Código 4801 incluído com sucesso.')).toBeInTheDocument())
    const post = fetch.mock.calls.find(([, i]) => i?.method === 'POST')!
    expect(JSON.parse(String(post[1]!.body))).toEqual({ tipo: 'PROGRAMA', codigo: '4801', descricao: 'Novo' })
  })
})
