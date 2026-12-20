import { fireEvent, screen, waitFor, within } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar } from '../../test/renderizar'
import UnidadesGestorasPage from './UnidadesGestorasPage.vue'

const faj = {
  id: 2,
  codigo: '420030',
  nome: 'FUNDO DE ASSISTÊNCIA JUDICIÁRIA - FAJ',
  sigla: 'FAJ',
  cnpj: '12345678000190',
  ativa: true,
  usaReceita: true,
  usaOrcamento: false,
  usaContratos: true,
  audespMunicipio: 7107,
  audespEntidade: 10048,
}

function simularApi(chamadas: { url: string; metodo: string; corpo: unknown }[]) {
  vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init) => {
    const u = String(url)
    const metodo = init?.method ?? 'GET'
    chamadas.push({ url: u, metodo, corpo: init?.body ? JSON.parse(String(init.body)) : null })
    if (u === '/api/v1/usuario-atual') {
      return new Response(JSON.stringify({ login: 'g', perfis: ['ADMINISTRADOR'], modulos: [], telaInicial: {} }))
    }
    if (u === '/api/v1/tabelas/unidades-gestoras' && metodo === 'GET') return new Response(JSON.stringify([faj]))
    if (metodo === 'POST') return new Response(JSON.stringify({ ...faj, id: 9 }), { status: 201 })
    if (metodo === 'PUT') return new Response(JSON.stringify(faj))
    return new Response('[]')
  })
}

describe('UnidadesGestorasPage', () => {
  afterEach(() => vi.restoreAllMocks())

  it('lista as UGs com CNPJ formatado e os módulos em que são usadas', async () => {
    simularApi([])
    await renderizar(UnidadesGestorasPage)
    expect(await screen.findByText('FUNDO DE ASSISTÊNCIA JUDICIÁRIA - FAJ')).toBeInTheDocument()
    expect(screen.getByText('12.345.678/0001-90')).toBeInTheDocument()
    expect(screen.getByText('Receita, Contratos')).toBeInTheDocument()
    expect(screen.getByText('Ativa')).toBeInTheDocument()
  })

  it('valida e inclui uma nova UG', async () => {
    const chamadas: { url: string; metodo: string; corpo: unknown }[] = []
    simularApi(chamadas)
    await renderizar(UnidadesGestorasPage)
    await fireEvent.click(await screen.findByRole('button', { name: /Adicionar/ }))
    const dialogo = await screen.findByRole('dialog', { name: /Unidade Gestora/ })

    await fireEvent.click(within(dialogo).getByRole('button', { name: 'Salvar' }))
    expect(await within(dialogo).findByText(/O código da UG tem 6 números/)).toBeInTheDocument()
    expect(within(dialogo).getByText('Informe o nome')).toBeInTheDocument()
    expect(chamadas.some((c) => c.metodo === 'POST')).toBe(false)

    await fireEvent.update(within(dialogo).getByLabelText(/Código/), '420999')
    await fireEvent.update(within(dialogo).getByLabelText(/Nome/), 'Nova unidade')
    await fireEvent.update(within(dialogo).getByLabelText('Sigla'), 'NOVA')
    await fireEvent.click(within(dialogo).getByRole('checkbox', { name: 'Orçamento' }))
    await fireEvent.click(within(dialogo).getByRole('button', { name: 'Salvar' }))

    await waitFor(() => expect(chamadas.some((c) => c.metodo === 'POST')).toBe(true))
    const post = chamadas.find((c) => c.metodo === 'POST')!
    expect(post.url).toBe('/api/v1/tabelas/unidades-gestoras')
    expect(post.corpo).toMatchObject({
      codigo: '420999',
      nome: 'Nova unidade',
      sigla: 'NOVA',
      cnpj: '',
      usaReceita: true,
      usaOrcamento: false,
      usaContratos: true,
    })
  })

  it('altera uma UG sem mudar o código', async () => {
    const chamadas: { url: string; metodo: string; corpo: unknown }[] = []
    simularApi(chamadas)
    await renderizar(UnidadesGestorasPage)
    await fireEvent.click(await screen.findByRole('button', { name: 'Alterar UG 420030' }))
    const dialogo = await screen.findByRole('dialog', { name: /Unidade Gestora/ })
    expect(within(dialogo).getByLabelText(/Código/)).toHaveAttribute('readonly')

    await fireEvent.click(within(dialogo).getByRole('checkbox', { name: 'Ativa' }))
    await fireEvent.click(within(dialogo).getByRole('button', { name: 'Salvar' }))

    await waitFor(() => expect(chamadas.some((c) => c.metodo === 'PUT')).toBe(true))
    const put = chamadas.find((c) => c.metodo === 'PUT')!
    expect(put.url).toBe('/api/v1/tabelas/unidades-gestoras/2')
    expect(put.corpo).toMatchObject({
      nome: faj.nome,
      cnpj: '12345678000190',
      ativa: false,
      usaOrcamento: false,
      audespMunicipio: 7107,
      audespEntidade: 10048,
    })
    expect(put.corpo).not.toHaveProperty('codigo')
  })
})
