import { describe, expect, it } from 'vitest'
import { moduloDaRota, MODULOS } from '../inicio/modulos'
import { lerNumero } from '../receita/formato'
import { filtrosVazios, formatarQuantidade, numeroParaTexto, parametros } from './atas'

describe('atas', () => {
  it('lê de volta o mesmo número que a tela mostra', () => {
    for (const n of [300, 1500, 12345, 1234.5, 1_000_000, 0.5]) expect(lerNumero(numeroParaTexto(n, 3), 3)).toBe(n)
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
