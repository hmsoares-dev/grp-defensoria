import { screen } from '@testing-library/vue'
import { afterEach, expect, it, vi } from 'vitest'
import { renderizar } from '../../../test/renderizar'
import CartaoGarantias from './CartaoGarantias.vue'

afterEach(() => vi.restoreAllMocks())

it('mostra a garantia vencida e quantos contratos estão sem data de validade', async () => {
  vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) => {
    if (!String(url).endsWith('/contratos/vencimentos-garantia')) return new Response(JSON.stringify({ podeAlterar: false, regras: [] }))
    return new Response(JSON.stringify({
      porFaixa: { VENCIDO: 1, FAIXA_1: 0, FAIXA_2: 0, FAIXA_3: 0, FAIXA_4: 0 },
      proximos: [{
        id: 7, numeroFormatado: '0000000012/2026', fornecedores: [{ id: 1, documento: '1', nome: 'Limpa Ltda' }],
        diasParaVencimento: 300, alerta: null,
        garantia: { validade: '2026-12-20', diasParaVencimento: -8, alerta: 'VENCIDO', terminaAntesDoContrato: true },
      }],
      semValidade: 2,
    }))
  })
  await renderizar(CartaoGarantias)
  expect(await screen.findByRole('link', { name: '0000000012/2026' })).toHaveAttribute('href', '/contratos/7')
  expect(screen.getByText(/Venceu há 8 dias/)).toBeInTheDocument()
  expect(screen.getByText(/2 contrato\(s\) com garantia sem data de validade/)).toBeInTheDocument()
})
