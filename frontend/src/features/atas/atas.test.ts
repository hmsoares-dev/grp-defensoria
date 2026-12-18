import { describe, expect, it } from 'vitest'
import { moduloDaRota, MODULOS } from '../inicio/modulos'
import { filtrosVazios, formatarQuantidade, lerNumero, numeroParaTexto, parametros } from './atas'

describe('atas', () => {
  it('lê quantidades e preços com casas decimais limitadas', () => {
    expect(lerNumero('1.234,5678', 4)).toBe(1234.5678)
    expect(lerNumero('23,87', 4)).toBe(23.87)
    expect(lerNumero('2,5', 3)).toBe(2.5)
    expect(lerNumero('1,23456', 4)).toBeNaN()
    expect(lerNumero('abc', 3)).toBeNaN()
    expect(numeroParaTexto(1234.5, 3)).toBe('1.234,5')
    expect(formatarQuantidade(300)).toBe('300')
  })

  it('monta os filtros da pesquisa como no sistema atual', () => {
    expect(parametros(filtrosVazios())).toBe('?situacao=EM_EXECUCAO')
    const f = { ...filtrosVazios(), fornecedor: ' planet ', tipo: 'SERVICO' as const, vencimento: 'vencidos' as const, situacao: [] }
    expect(parametros(f)).toBe('?fornecedor=planet&tipo=SERVICO&vencidos=true')
  })

  it('é um módulo próprio, com menu e rotas', () => {
    expect(MODULOS.atas.inicio).toBe('/atas')
    expect(moduloDaRota('/atas/12')).toBe('atas')
    expect(moduloDaRota('/atas/nova')).toBe('atas')
  })
})
