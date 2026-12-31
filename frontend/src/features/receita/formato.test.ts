import { describe, expect, it } from 'vitest'
import { formatarData, lerNumero, lerValor } from './formato'

describe('lerValor', () => {
  it.each([
    ['1.234,56', 1234.56],
    ['1234,5', 1234.5],
    ['1234.56', 1234.56],
    ['R$ 10,00', 10],
    ['10', 10],
    ['1.500', 1500],
    ['1.234.567,8', 1234567.8],
    ['0,05', 0.05],
  ])('lê %s', (texto, esperado) => expect(lerValor(texto)).toBe(esperado))

  it.each(['', 'abc', '1,234', '12,345', '12.34,56', '12,3.4', '1..234,5', '1.23,45', '0.500', '1234.567,8', '-5'])('rejeita %s', (texto) => expect(lerValor(texto)).toBeNaN())
})

it('lê mais casas e negativos só quando pedido', () => {
  expect(lerNumero('1.234,5678', 4)).toBe(1234.5678)
  expect(lerNumero('0.500', 3)).toBe(0.5)
  expect(lerNumero('1.500', 4)).toBe(1500)
  expect(lerNumero('1,23456', 4)).toBeNaN()
  expect(lerNumero('-3,5', 4, true)).toBe(-3.5)
})

it('formata data sem fuso', () => expect(formatarData('2026-11-01')).toBe('01/11/2026'))
