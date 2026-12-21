import { describe, expect, it } from 'vitest'
import { moduloDaRota, MODULOS } from '../inicio/modulos'
import { mascaraProcesso, modalidadesDaForma, opcoesPncp, percentualEconomia, textoEnvio, totalItens, type Dominios } from './licitacoes'

describe('licitacoes', () => {
  it('é um módulo próprio, com menu e rotas', () => {
    expect(MODULOS.licitacoes.inicio).toBe('/licitacoes')
    expect(moduloDaRota('/licitacoes/processos/3')).toBe('licitacoes')
    expect(moduloDaRota('/licitacoes')).toBe('licitacoes')
    expect(MODULOS.pca.inicio).toBe('/pca')
    expect(moduloDaRota('/pca/planos/2')).toBe('pca')
    expect(moduloDaRota('/pca/demandas/nova')).toBe('pca')
    expect(MODULOS.licitacoes.secoes.flatMap((s) => s.itens).some((i) => i.para.startsWith('/pca'))).toBe(false)
  })

  it('diz o que aconteceu com cada envio ao PNCP', () => {
    expect(textoEnvio({ situacao: 'CONCLUIDO', aConferir: false, statusHttp: 201 })).toBe('ok (HTTP 201)')
    expect(textoEnvio({ situacao: 'CONCLUIDO', aConferir: false, statusHttp: null })).toBe('ok, conferido no portal')
    expect(textoEnvio({ situacao: 'RECUSADO', aConferir: false, statusHttp: 422 })).toBe('falhou (HTTP 422)')
    expect(textoEnvio({ situacao: 'INCERTO', aConferir: true, statusHttp: null })).toContain('confira no portal')
    expect(textoEnvio({ situacao: 'ENVIANDO', aConferir: true, statusHttp: null })).toContain('confira no portal')
  })

  it('soma os itens da demanda como o servidor', () => {
    expect(totalItens([{ quantidade: 40, valorUnitario: 850.5 }, { quantidade: 3, valorUnitario: 0.333 }])).toBeCloseTo(34021, 2)
    expect(totalItens([{ quantidade: null, valorUnitario: 10 }])).toBe(0)
  })

  it('aplica a máscara AAAA/NNNNNNN do processo', () => {
    expect(mascaraProcesso('20260014587')).toBe('2026/0014587')
    expect(mascaraProcesso('2026')).toBe('2026')
    expect(mascaraProcesso('2026/00145879999')).toBe('2026/0014587')
  })

  it('limita a modalidade à forma de contratação', () => {
    const todas = [6, 8, 9, 4].map((value) => ({ value, label: String(value) }))
    expect(modalidadesDaForma('DISPENSA', todas).map((o) => o.value)).toEqual([8])
    expect(modalidadesDaForma('INEXIGIBILIDADE', todas).map((o) => o.value)).toEqual([9])
    expect(modalidadesDaForma('LICITACAO', todas).map((o) => o.value)).toEqual([6, 4])
  })

  it('mostra só códigos ativos do PNCP, mais o já escolhido', () => {
    const d = {
      tabelas: { MODALIDADE: [{ codigo: 1, nome: 'Leilão eletrônico', ativo: true }, { codigo: 2, nome: 'Diálogo', ativo: false }] },
      secoes: [],
    } as unknown as Dominios
    expect(opcoesPncp(d, 'MODALIDADE').map((o) => o.value)).toEqual([1])
    expect(opcoesPncp(d, 'MODALIDADE', 2).map((o) => o.label)).toEqual(['1 - Leilão eletrônico', '2 - Diálogo'])
  })

  it('calcula a economia da licitação', () => {
    expect(percentualEconomia(42500, 40500)).toBe(4.71)
    expect(percentualEconomia(0, 100)).toBe(0)
  })
})
