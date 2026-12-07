import { describe, expect, it } from 'vitest'
import { formatarData, lerValor } from './formato'

describe('lerValor', () => {
  it.each([
    ['1.234,56', 1234.56],
    ['1234,5', 1234.5],
    ['1234.56', 1234.56],
    ['R$ 10,00', 10],
    ['10', 10],
  ])('lê %s', (texto, esperado) => expect(lerValor(texto)).toBe(esperado))

  it.each(['', 'abc', '1,234', '12,345'])('rejeita %s', (texto) => expect(lerValor(texto)).toBeNaN())
})

it('formata data sem fuso', () => expect(formatarData('2026-11-01')).toBe('01/11/2026'))
