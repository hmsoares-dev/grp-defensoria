import { waitFor } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import App from '../App.vue'
import { renderizar, usuarioTeste } from '../test/renderizar'
import { textoGrafico } from './graficos'
import { aplicarLetra, iniciarLetra } from './letras'

const letra = () => document.documentElement.style.getPropertyValue('--grp-letra')

describe('letras', () => {
  afterEach(() => {
    vi.restoreAllMocks()
    aplicarLetra()
    localStorage.clear()
  })

  it('usa nas telas e nos gráficos a letra definida em Tabelas', async () => {
    const aparencia = { tema: 'CLARO', temas: [{ codigo: 'CLARO', nome: 'Claro', cores: {} }], letra: 'LEXEND' }
    vi.spyOn(globalThis, 'fetch').mockImplementation(async () => new Response(JSON.stringify(usuarioTeste('CONSULTA', 'teste', { aparencia }))))
    await renderizar(App)
    await waitFor(() => expect(letra()).toContain('Lexend'))
    await waitFor(() => expect(textoGrafico().fontFamily).toContain('Lexend'))
  })

  it('abre na última letra do navegador e ignora valor desconhecido', () => {
    localStorage.setItem('grp.letra', 'ATKINSON')
    iniciarLetra()
    expect(letra()).toContain('Atkinson')
    localStorage.setItem('grp.letra', 'GOTICA')
    iniciarLetra()
    expect(letra()).toContain('Figtree')
  })
})
