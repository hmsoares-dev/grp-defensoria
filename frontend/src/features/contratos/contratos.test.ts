import { describe, expect, it } from 'vitest'
import { calcularDataFinal, cnpjValido, diaSeguinte, valorReajuste, cpfValido, filtrosVazios, formatarDocumento, parametros, textoVencimento } from './contratos'

describe('contratos', () => {
  it('calcula a data final como o servidor', () => {
    // casos reais do sistema atual
    expect(calcularDataFinal('2024-07-01', 30, 'MESES')).toBe('2026-12-31')
    expect(calcularDataFinal('2025-01-11', 24, 'MESES')).toBe('2027-01-10')
    expect(calcularDataFinal('2026-01-31', 1, 'MESES')).toBe('2026-02-27')
    expect(calcularDataFinal('2026-12-09', 20, 'DIAS')).toBe('2026-12-28')
    expect(calcularDataFinal(null, 12, 'MESES')).toBeNull()
  })

  it('valida e formata CNPJ e CPF', () => {
    expect(cnpjValido('11.222.333/0001-81')).toBe(true)
    expect(cnpjValido('11.222.333/0001-80')).toBe(false)
    expect(cpfValido('529.982.247-25')).toBe(true)
    expect(cpfValido('111.111.111-11')).toBe(false)
    expect(formatarDocumento('11222333000181')).toBe('11.222.333/0001-81')
    expect(formatarDocumento('52998224725')).toBe('529.982.247-25')
    // CNPJ alfanumérico (exemplo da Receita Federal)
    expect(cnpjValido('12.ABC.345/01DE-35')).toBe(true)
    expect(cnpjValido('12.abc.345/01de-35')).toBe(true)
    expect(cnpjValido('12.ABC.345/01DE-34')).toBe(false)
    expect(cnpjValido('12.ABC.345/01DE-3A')).toBe(false)
    expect(formatarDocumento('12ABC34501DE35')).toBe('12.ABC.345/01DE-35')
  })

  it('monta os parâmetros da pesquisa', () => {
    const f = { ...filtrosVazios(), fornecedor: ' ciee ', vencimento: '30' as const, situacao: [] }
    expect(parametros(f)).toBe('?fornecedor=ciee&vencendoEmDias=30')
    expect(parametros({ ...filtrosVazios(), vencimento: 'vencidos' })).toBe(
      '?situacao=AGUARDANDO_ORDEM_SERVICO&situacao=EM_EXECUCAO&vencidos=true',
    )
  })

  it('escreve o vencimento por extenso', () => {
    expect(textoVencimento(13)).toBe('Vence em 13 dias')
    expect(textoVencimento(1)).toBe('Vence amanhã')
    expect(textoVencimento(0)).toBe('Vence hoje')
    expect(textoVencimento(-5)).toBe('Venceu há 5 dias')
  })

  it('calcula o valor do reajuste e o dia seguinte ao fim da vigência', () => {
    expect(valorReajuste(150000.6, 4.5)).toBe(6750.03)
    expect(valorReajuste(1000, 3.1234)).toBe(31.23)
    expect(diaSeguinte('2026-12-31')).toBe('2027-01-01')
    expect(diaSeguinte('2028-02-28')).toBe('2028-02-29')
  })
})
