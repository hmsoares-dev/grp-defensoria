import { afterEach, describe, expect, it } from 'vitest'
import { opcoesReceitaMensal } from '../features/receita/graficoReceita'
import { aplicarTema, contraste, cores, iniciarTema, temaAtual } from './temas'

const ESCURO = { fundo: '#121A17', texto: '#E6EDE9', primario: '#8FD3B6' }
const variavel = (nome: string) => document.documentElement.style.getPropertyValue(nome)

describe('temas', () => {
  afterEach(() => {
    aplicarTema()
    localStorage.clear()
  })

  it('troca as cores das telas e dos gráficos e volta ao claro', () => {
    aplicarTema('ESCURO', ESCURO)
    expect(document.documentElement.dataset.tema).toBe('escuro')
    expect(document.body).toHaveClass('body--dark')
    expect(variavel('--grp-fundo')).toBe('#121A17')
    expect((opcoesReceitaMensal([], 1).textStyle as { color: string }).color).toBe('#E6EDE9')

    aplicarTema('CLARO')
    expect(document.body).not.toHaveClass('body--dark')
    expect(variavel('--grp-fundo')).toBe('#FFFFFF')
    expect(cores.primario).toBe('#12493C')
  })

  it('abre no último tema do navegador e imprime no claro', () => {
    aplicarTema('ESCURO', ESCURO, { primario: '#123C6B' })
    const guardado = localStorage.getItem('grp.tema')!
    aplicarTema()
    localStorage.setItem('grp.tema', guardado)
    iniciarTema()
    expect(temaAtual.value).toBe('ESCURO')
    expect(variavel('--grp-fundo')).toBe('#121A17')
    window.dispatchEvent(new Event('beforeprint'))
    expect(variavel('--grp-fundo')).toBe('#FFFFFF')
    expect(variavel('--grp-primario')).toBe('#123C6B')
    window.dispatchEvent(new Event('afterprint'))
    expect(variavel('--grp-fundo')).toBe('#121A17')
  })

  it('usa as cores do claro definidas em Tabelas', () => {
    aplicarTema('CLARO', { primario: '#123C6B' })
    expect(variavel('--grp-primario')).toBe('#123C6B')
    expect(document.body).not.toHaveClass('body--dark')
  })

  it('valor estragado no navegador não impede a abertura', () => {
    localStorage.setItem('grp.tema', '{')
    iniciarTema()
    expect(temaAtual.value).toBe('CLARO')
  })

  it('calcula o contraste das WCAG', () => {
    expect(contraste('#000000', '#FFFFFF')).toBeCloseTo(21, 2)
    expect(contraste('#767676', '#FFFFFF')).toBeCloseTo(4.54, 2)
  })
})
