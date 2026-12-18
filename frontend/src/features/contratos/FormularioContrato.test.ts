import { fireEvent, screen, waitFor } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar } from '../../test/renderizar'
import FormularioContrato from './FormularioContrato.vue'

const fornecedor = {
  id: 3,
  tipoPessoa: 'JURIDICA',
  documento: '11222333000181',
  nome: 'Móveis Ltda',
  ativo: true,
}

describe('FormularioContrato', () => {
  afterEach(() => vi.restoreAllMocks())

  it('aponta os campos obrigatórios e mostra a data final calculada', async () => {
    const posts: unknown[] = []
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
      const u = String(url)
      if (init?.method === 'POST') posts.push(JSON.parse(String(init.body)))
      if (u.startsWith('/api/v1/fornecedores')) return new Response(JSON.stringify([fornecedor]))
      return new Response('[]')
    })
    await renderizar(FormularioContrato)

    await fireEvent.click(screen.getByRole('button', { name: /Salvar contrato/ }))
    expect(await screen.findByText('Informe o processo administrativo')).toBeInTheDocument()
    expect(screen.getByText('Informe o objeto')).toBeInTheDocument()
    expect(screen.getByText('Informe ao menos um fornecedor')).toBeInTheDocument()
    expect(screen.getByText('Informe a modalidade')).toBeInTheDocument()
    expect(screen.getByText('Informe o início da vigência')).toBeInTheDocument()
    expect(posts).toHaveLength(0)

    await fireEvent.update(screen.getByLabelText('Início da vigência *'), '2024-07-01')
    await fireEvent.update(screen.getByLabelText('Prazo de vigência *'), '30')
    await waitFor(() => expect(screen.getByText('31/12/2026')).toBeInTheDocument())

    await fireEvent.click(screen.getByLabelText('Contrato com reajuste'))
    await fireEvent.click(screen.getByRole('button', { name: /Salvar contrato/ }))
    expect(await screen.findByText('Informe o mês')).toBeInTheDocument()
  })
})
