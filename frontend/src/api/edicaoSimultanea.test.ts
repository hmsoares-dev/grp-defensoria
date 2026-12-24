import { screen, waitFor } from '@testing-library/vue'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { defineComponent, h } from 'vue'
import { renderizar } from '../test/renderizar'
import { ErroApi, putJson } from './cliente'
import { recarregar } from './edicaoSimultanea'

const json = (status: number, corpo: unknown) =>
  new Response(JSON.stringify(corpo), { status, headers: { 'Content-Type': 'application/json' } })

const conflito = (versaoAtual = 'Contrato:12:4') =>
  json(409, {
    detail: 'Este registro foi alterado depois que você o abriu.',
    versaoAtual,
    alteradoPor: 'joana.lima',
    alteradoEm: '2026-12-23T14:30:00Z',
  })

const versaoEnviada = (n: number) =>
  ((vi.mocked(fetch).mock.calls[n]![1] as RequestInit).headers as Record<string, string>)['X-GRP-Versao']

describe('edição simultânea', () => {
  beforeEach(() => {
    vi.stubGlobal('fetch', vi.fn())
    renderizar(defineComponent({ render: () => h('div') }))
  })
  afterEach(() => vi.unstubAllGlobals())

  it('manda a versão que a tela abriu e, sem conflito, não pergunta nada', async () => {
    vi.mocked(fetch).mockResolvedValueOnce(json(200, { ok: true }))
    expect(await putJson('/contratos/12', {}, 'Contrato:12:3')).toEqual({ ok: true })
    expect(versaoEnviada(0)).toBe('Contrato:12:3')
    expect(screen.queryByRole('alertdialog')).toBeNull()
  })

  it('avisa quem alterou e só grava por cima se a pessoa confirmar', async () => {
    vi.mocked(fetch).mockResolvedValueOnce(conflito()).mockResolvedValueOnce(json(200, { ok: true }))
    const gravacao = putJson('/contratos/12', { objeto: 'meu' }, 'Contrato:12:3')
    expect(await screen.findByText('joana.lima')).toBeTruthy()
    expect(screen.getByText(/23\/12\/2026, 11:30/)).toBeTruthy()
    expect(fetch).toHaveBeenCalledTimes(1)
    await userEvent.click(screen.getByRole('button', { name: 'Gravar mesmo assim' }))
    expect(await gravacao).toEqual({ ok: true })
    expect(versaoEnviada(1)).toBe('Contrato:12:4')
  })

  it('voltar ao formulário não grava nada', async () => {
    vi.mocked(fetch).mockResolvedValueOnce(conflito())
    const gravacao = putJson('/contratos/12', {}, 'Contrato:12:3').catch((e: unknown) => e)
    await userEvent.click(await screen.findByRole('button', { name: 'Voltar ao formulário' }))
    const erro = await gravacao
    expect(erro).toBeInstanceOf(ErroApi)
    expect((erro as ErroApi).message).toContain('Nada foi gravado')
    expect(fetch).toHaveBeenCalledTimes(1)
  })

  it('descartar a própria alteração recarrega a tela', async () => {
    const pagina = vi.spyOn(recarregar, 'pagina').mockImplementation(() => undefined)
    vi.mocked(fetch).mockResolvedValueOnce(conflito())
    const gravacao = putJson('/contratos/12', {}, 'Contrato:12:3').catch((e: unknown) => e)
    await userEvent.click(await screen.findByRole('button', { name: 'Descartar a minha e ver a atual' }))
    await gravacao
    expect(pagina).toHaveBeenCalledOnce()
    expect(fetch).toHaveBeenCalledTimes(1)
  })

  it('duas gravações no mesmo instante: repete uma vez para trazer o aviso completo', async () => {
    vi.mocked(fetch)
      .mockResolvedValueOnce(json(409, { detail: 'Tente de novo.', repetir: true }))
      .mockResolvedValueOnce(conflito())
    const gravacao = putJson('/contratos/12', {}, 'Contrato:12:3').catch((e: unknown) => e)
    await userEvent.click(await screen.findByRole('button', { name: 'Voltar ao formulário' }))
    await gravacao
    await waitFor(() => expect(fetch).toHaveBeenCalledTimes(2))
  })
})
