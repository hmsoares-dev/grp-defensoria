import { fireEvent, screen, waitFor } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import App from '../App.vue'
import { aplicarTema } from '../tema/temas'
import { renderizar, usuarioTeste } from '../test/renderizar'

const TEMAS = [
  { codigo: 'CLARO', nome: 'Claro', cores: {} },
  { codigo: 'ESCURO', nome: 'Escuro', cores: { fundo: '#121A17' } },
  { codigo: 'ALTO_CONTRASTE', nome: 'Alto contraste', cores: { fundo: '#000000' } },
]
const usuario = (tema: string, temas = TEMAS) => JSON.stringify(usuarioTeste('CONSULTA', 'teste', { aparencia: { tema, temas } }))
const tema = () => document.documentElement.dataset.tema

describe('SeletorTema', () => {
  afterEach(() => {
    vi.restoreAllMocks()
    aplicarTema()
    localStorage.clear()
  })

  it('abre no tema do usuário e grava a troca', async () => {
    const fetch = vi.spyOn(globalThis, 'fetch').mockImplementation(async (_u, init) => new Response(usuario(init?.method === 'PUT' ? 'ALTO_CONTRASTE' : 'ESCURO')))
    await renderizar(App)
    await waitFor(() => expect(tema()).toBe('escuro'))
    await fireEvent.click(await screen.findByRole('button', { name: 'Aparência' }))
    await fireEvent.click(await screen.findByRole('radio', { name: 'Alto contraste' }))
    await waitFor(() => expect(tema()).toBe('alto-contraste'))
    const envio = fetch.mock.calls.find(([, init]) => init?.method === 'PUT')
    expect(String(envio?.[0])).toBe('/api/v1/usuario-atual/tema')
    expect(JSON.parse(String(envio?.[1]?.body))).toEqual({ tema: 'ALTO_CONTRASTE' })
  })

  it('se não conseguir gravar, volta ao tema anterior e avisa', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (_u, init) =>
      init?.method === 'PUT' ? new Response(JSON.stringify({ detail: 'O tema escuro não está disponível.' }), { status: 422 }) : new Response(usuario('CLARO')))
    await renderizar(App)
    await fireEvent.click(await screen.findByRole('button', { name: 'Aparência' }))
    await fireEvent.click(await screen.findByRole('radio', { name: 'Escuro' }))
    expect(await screen.findByText('O tema escuro não está disponível.')).toBeInTheDocument()
    expect(tema()).toBe('claro')
  })

  it('sem outros temas disponíveis, o botão não aparece', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async () => new Response(usuario('CLARO', TEMAS.slice(0, 1))))
    await renderizar(App)
    await screen.findByText('Defensoria Pública do Estado de São Paulo')
    await waitFor(() => expect(fetch).toHaveBeenCalled())
    expect(screen.queryByRole('button', { name: 'Aparência' })).not.toBeInTheDocument()
  })
})
