import { describe, expect, it } from 'vitest'
import { rotas, tituloDaRota } from './router'

describe('rotas', () => {
  it('termina com a página de endereço não encontrado', () => {
    const ultima = rotas[rotas.length - 1]
    expect(ultima.path).toBe('/:pathMatch(.*)*')
    expect(ultima.meta?.titulo).toBe('Página não encontrada')
  })

  it('monta o título da aba pelo módulo ou pelo título da tela', () => {
    expect(tituloDaRota('/')).toBe('Início · GRP')
    expect(tituloDaRota('/contratos/12')).toBe('Contratos · GRP')
    expect(tituloDaRota('/frota/veiculos')).toBe('Frota · GRP')
    expect(tituloDaRota('/qualquer', 'Página não encontrada')).toBe('Página não encontrada · GRP')
    expect(tituloDaRota('/endereco-sem-modulo')).toBe('GRP · Defensoria Pública de SP')
  })
})
