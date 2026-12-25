import { screen, waitFor } from '@testing-library/vue'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { defineComponent, h } from 'vue'
import { renderizar } from '../test/renderizar'
import { deleteJson, ErroApi, postJson, putJson } from './cliente'

const json = (status: number, corpo: unknown) =>
  new Response(JSON.stringify(corpo), { status, headers: { 'Content-Type': 'application/json' } })
const trava = (liberar: string, regra: string, minimo = 10) => json(422, { detail: `Consequência de ${regra}.`, liberar, regra, minimo })
const cabecalhosDe = (n: number) => (vi.mocked(fetch).mock.calls[n]![1] as RequestInit).headers as Record<string, string>

describe('liberação do Administrador Geral', () => {
  beforeEach(async () => {
    vi.stubGlobal('fetch', vi.fn())
    await renderizar(defineComponent({ render: () => h('div') }))
  })
  afterEach(() => vi.unstubAllGlobals())

  it('explica a consequência, exige a justificativa e repete o pedido com ela', async () => {
    vi.mocked(fetch).mockResolvedValueOnce(trava('PAGAMENTO_SEM_ATESTE', 'Pagamento sem ateste', 15)).mockResolvedValueOnce(json(201, { id: 5 }))
    const gravacao = postJson('/pagamentos', { valor: 1 })
    const campo = await screen.findByLabelText(/Justificativa/)
    expect(screen.getByRole('alertdialog', { name: 'Liberar: Pagamento sem ateste' })).toHaveTextContent('Consequência de')
    await userEvent.type(campo, 'curta')
    await userEvent.click(screen.getByRole('button', { name: /Liberar e gravar/ }))
    expect(await screen.findByText(/pelo menos 15 letras/)).toBeInTheDocument()
    expect(fetch).toHaveBeenCalledTimes(1)

    await userEvent.clear(campo)
    await userEvent.type(campo, 'Ação urgente nº 3')
    await userEvent.click(screen.getByRole('button', { name: /Liberar e gravar/ }))
    expect(await gravacao).toEqual({ id: 5 })
    expect(cabecalhosDe(0)['X-GRP-Liberar']).toBeUndefined()
    expect(cabecalhosDe(1)['X-GRP-Liberar']).toBe('PAGAMENTO_SEM_ATESTE')
    expect(decodeURIComponent(cabecalhosDe(1)['X-GRP-Justificativa']!)).toBe('Ação urgente nº 3')
  })

  it('pergunta cada regra da mesma gravação, aproveitando a justificativa', async () => {
    vi.mocked(fetch)
      .mockResolvedValueOnce(trava('MES_FECHADO', 'Mês fechado'))
      .mockResolvedValueOnce(trava('RECEITA_ESTORNADA', 'Receita estornada'))
      .mockResolvedValueOnce(json(200, { ok: true }))
    const gravacao = putJson('/x', {}, 'X:1:1')
    await userEvent.type(await screen.findByLabelText(/Justificativa/), 'Correção de lançamento')
    await userEvent.click(screen.getByRole('button', { name: /Liberar e gravar/ }))
    const segunda = await screen.findByRole('alertdialog', { name: 'Liberar: Receita estornada' })
    await waitFor(() => expect(segunda.querySelector('textarea')).toHaveValue('Correção de lançamento'))
    await userEvent.click([...segunda.querySelectorAll('button')].at(-1)!)
    expect(await gravacao).toEqual({ ok: true })
    expect(cabecalhosDe(2)['X-GRP-Liberar']).toBe('MES_FECHADO,RECEITA_ESTORNADA')
    expect(cabecalhosDe(2)['X-GRP-Versao']).toBe('X:1:1')
  })

  it('cancelar não grava nada', async () => {
    vi.mocked(fetch).mockResolvedValueOnce(trava('EXCLUSAO_EM_CADEIA', 'Exclusão em cadeia'))
    const gravacao = deleteJson('/empenhos/1').catch((e: unknown) => e)
    await userEvent.click(await screen.findByRole('button', { name: 'Cancelar' }))
    const erro = (await gravacao) as ErroApi
    expect(erro).toBeInstanceOf(ErroApi)
    expect(erro.message).toContain('Nada foi gravado')
    expect(fetch).toHaveBeenCalledTimes(1)
  })
})
