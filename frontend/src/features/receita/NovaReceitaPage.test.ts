import { fireEvent, screen, waitFor } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar } from '../../test/renderizar'
import NovaReceitaPage from './NovaReceitaPage.vue'

const respostas: Record<string, unknown> = {
  '/api/v1/unidades-gestoras?modulo=receita': [{ id: 1, codigo: '420101', nome: 'DEFENSORIA GERAL' }],
  '/api/v1/naturezas-receita': [{ id: 1, codigo: '1122.01.11', descricao: 'TAXA FAJ' }],
  '/api/v1/fontes-recurso': [{ id: 2, codigo: '002.001.055', descricao: 'TX EXTRAJUD' }],
}

/** Digita no q-select pesquisável (abre a lista filtrada) e escolhe a opção. */
async function escolher(rotulo: RegExp, opcao: string) {
  const campo = screen.getByLabelText(rotulo) as HTMLInputElement
  campo.focus()
  await fireEvent.focus(campo)
  await fireEvent.update(campo, opcao.slice(0, 6))
  await fireEvent.click(await screen.findByRole('option', { name: opcao }))
  await waitFor(() => expect(screen.queryByRole('listbox')).not.toBeInTheDocument())
}

describe('NovaReceitaPage', () => {
  afterEach(() => vi.restoreAllMocks())

  it('valida os campos obrigatórios antes de enviar', async () => {
    const fetch = vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) =>
      new Response(JSON.stringify(respostas[String(url)] ?? [])),
    )
    await renderizar(NovaReceitaPage, { rota: '/receitas/nova' })
    await fireEvent.click(await screen.findByRole('button', { name: /^Salvar$/ }))

    expect(await screen.findByText('Informe a Unidade Gestora')).toBeInTheDocument()
    expect(screen.getByText('Informe a natureza de receita')).toBeInTheDocument()
    expect(screen.getByText('Informe o valor')).toBeInTheDocument()
    expect(fetch).not.toHaveBeenCalledWith('/api/v1/arrecadacoes', expect.anything())
  })

  it('envia a receita e mostra a mensagem de erro da API', async () => {
    const fetch = vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
      if (String(url) === '/api/v1/arrecadacoes' && init?.method === 'POST') {
        return new Response(JSON.stringify({ detail: 'Já existe receita lançada nesta UG com o documento D1.' }), {
          status: 422,
        })
      }
      return new Response(JSON.stringify(respostas[String(url)] ?? []))
    })
    await renderizar(NovaReceitaPage, { rota: '/receitas/nova' })
    await waitFor(() => expect(fetch).toHaveBeenCalledTimes(4))

    await escolher(/Unidade Gestora/, '420101 - DEFENSORIA GERAL')
    await fireEvent.update(screen.getByLabelText(/Data do crédito/), '2026-11-10')
    await escolher(/Natureza de receita/, '1122.01.11 - TAXA FAJ')
    await escolher(/Fonte de recurso/, '002.001.055 - TX EXTRAJUD')
    await fireEvent.update(screen.getByLabelText(/Número do documento/), 'D1')
    await fireEvent.update(screen.getByLabelText(/Valor/), '1.234,56')
    await fireEvent.click(screen.getByRole('button', { name: /^Salvar$/ }))

    expect(await screen.findByText('Já existe receita lançada nesta UG com o documento D1.')).toBeInTheDocument()
    const envio = fetch.mock.calls.find(([url]) => String(url) === '/api/v1/arrecadacoes')!
    expect(JSON.parse(String(envio[1]!.body))).toMatchObject({
      unidadeGestoraId: 1,
      dataCredito: '2026-11-10',
      competencia: 11,
      naturezaId: 1,
      fonteId: 2,
      valor: 1234.56,
      tipoDocumento: 'DEPOSITO',
      numeroDocumento: 'D1',
    })
  })

  it('avisa quando a receita parece repetida e só grava com a confirmação', async () => {
    const corpos: Record<string, unknown>[] = []
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
      if (String(url) === '/api/v1/arrecadacoes' && init?.method === 'POST') {
        const corpo = JSON.parse(String(init.body))
        corpos.push(corpo)
        return corpo.confirmarRepetida
          ? new Response(JSON.stringify({ id: 9, valor: 10 }), { status: 201 })
          : new Response(JSON.stringify({ detail: 'Já existe uma receita com a mesma UG.', confirmar: true }), { status: 409 })
      }
      return new Response(JSON.stringify(respostas[String(url)] ?? []))
    })
    const { router } = await renderizar(NovaReceitaPage, { rota: '/receitas/nova' })
    await screen.findByLabelText(/Unidade Gestora/)
    await escolher(/Unidade Gestora/, '420101 - DEFENSORIA GERAL')
    await fireEvent.update(screen.getByLabelText(/Data do crédito/), '2026-11-10')
    await escolher(/Natureza de receita/, '1122.01.11 - TAXA FAJ')
    await escolher(/Fonte de recurso/, '002.001.055 - TX EXTRAJUD')
    await fireEvent.update(screen.getByLabelText(/Valor/), '10')
    await fireEvent.click(screen.getByRole('button', { name: /^Salvar$/ }))

    expect(await screen.findByText('Já existe uma receita com a mesma UG.')).toBeInTheDocument()
    expect(corpos).toHaveLength(1)
    expect(corpos[0]).not.toHaveProperty('confirmarRepetida')
    await fireEvent.click(screen.getByRole('button', { name: 'Gravar assim mesmo' }))
    await waitFor(() => expect(router.currentRoute.value.fullPath).toBe('/receitas?salvo=1'))
    expect(corpos[1]).toMatchObject({ confirmarRepetida: true, valor: 10 })
  })

  it('volta para a lista ao salvar', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
      if (String(url) === '/api/v1/arrecadacoes' && init?.method === 'POST') {
        return new Response(JSON.stringify({ id: 9, valor: 10 }), { status: 201 })
      }
      return new Response(JSON.stringify(respostas[String(url)] ?? []))
    })
    const { router } = await renderizar(NovaReceitaPage, { rota: '/receitas/nova' })
    await screen.findByLabelText(/Unidade Gestora/)
    await escolher(/Unidade Gestora/, '420101 - DEFENSORIA GERAL')
    await fireEvent.update(screen.getByLabelText(/Data do crédito/), '2026-11-10')
    await escolher(/Natureza de receita/, '1122.01.11 - TAXA FAJ')
    await escolher(/Fonte de recurso/, '002.001.055 - TX EXTRAJUD')
    await fireEvent.update(screen.getByLabelText(/Valor/), '10')
    await fireEvent.click(screen.getByRole('button', { name: /^Salvar$/ }))

    await waitFor(() => expect(router.currentRoute.value.fullPath).toBe('/receitas?salvo=1'))
  })

  it('transferência do Tesouro não pede natureza', async () => {
    let corpo: Record<string, unknown> = {}
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
      if (String(url) === '/api/v1/arrecadacoes' && init?.method === 'POST') {
        corpo = JSON.parse(String(init.body))
        return new Response(JSON.stringify({ id: 9, valor: 10 }), { status: 201 })
      }
      return new Response(JSON.stringify(respostas[String(url)] ?? []))
    })
    const { router } = await renderizar(NovaReceitaPage, { rota: '/receitas/nova' })
    await fireEvent.click(await screen.findByRole('radio', { name: 'Transferência do Tesouro' }))
    await waitFor(() => expect(screen.queryByLabelText(/Natureza de receita/)).not.toBeInTheDocument())
    expect(screen.getByText(/não entra no Previsto x realizado/)).toBeInTheDocument()
    await escolher(/Unidade Gestora/, '420101 - DEFENSORIA GERAL')
    await escolher(/Fonte de recurso/, '002.001.055 - TX EXTRAJUD')
    await fireEvent.update(screen.getByLabelText(/Valor/), '10')
    await fireEvent.click(screen.getByRole('button', { name: /^Salvar$/ }))
    await waitFor(() => expect(router.currentRoute.value.fullPath).toBe('/receitas?salvo=1'))
    expect(corpo).toMatchObject({ tipo: 'TRANSFERENCIA_TESOURO', naturezaId: null, fonteId: 2, valor: 10 })
  })
})
