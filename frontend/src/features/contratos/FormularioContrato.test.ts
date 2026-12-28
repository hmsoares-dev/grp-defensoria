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
    expect(screen.queryByLabelText('Processo piloto')).not.toBeInTheDocument()
    expect(screen.queryByLabelText('Processo de pagamento')).not.toBeInTheDocument()
    for (const forma of ['Licitação', 'Dispensa', 'Inexigibilidade']) {
      expect(screen.getByRole('radio', { name: forma })).toBeInTheDocument()
    }
    expect(screen.getByLabelText('Publicação no DOE/PNCP')).toBeInTheDocument()

    await fireEvent.update(screen.getByLabelText('Início da vigência *'), '2024-07-01')
    await fireEvent.update(screen.getByLabelText('Prazo de vigência *'), '30')
    await waitFor(() => expect(screen.getByText('31/12/2026')).toBeInTheDocument())

    await fireEvent.update(screen.getByLabelText('Processo administrativo *'), '2026/001')
    await fireEvent.update(screen.getByLabelText('Assinatura'), '2099-01-10')
    await fireEvent.click(screen.getByRole('button', { name: /Salvar contrato/ }))
    expect(await screen.findByText('Use o formato AAAA/NNNNNNN (ex.: 2026/0014587)')).toBeInTheDocument()
    expect(screen.getByText('Não pode ser data futura')).toBeInTheDocument()

    await fireEvent.click(screen.getByLabelText('Contrato com reajuste'))
    await fireEvent.click(screen.getByRole('button', { name: /Salvar contrato/ }))
    expect(await screen.findByText('Informe o mês')).toBeInTheDocument()
  })

  it('só libera a data da devolução quando a garantia tem devolução', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async () => new Response('[]'))
    await renderizar(FormularioContrato)
    await fireEvent.click(screen.getByLabelText('Contrato com garantia'))
    expect(await screen.findByLabelText('Data da devolução')).toBeDisabled()
    await fireEvent.click(screen.getByLabelText('Garantia com devolução'))
    await waitFor(() => expect(screen.getByLabelText('Data da devolução')).toBeEnabled())
  })
})
