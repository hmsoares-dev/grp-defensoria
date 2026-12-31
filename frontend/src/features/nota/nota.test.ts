import { fireEvent, screen } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar } from '../../test/renderizar'
import LerNota from './LerNota.vue'
import { avisosDaNota, faltaNaNota, mesmoNumero, type NotaLida } from './nota'

const NOTA: NotaLida = {
  modelo: 'NF-e', numero: '456', emissao: '2026-11-30', valor: 1234.5, emitenteDocumento: '90550101000129', emitenteNome: 'Limpeza Ltda',
  tomadorDocumento: null, tomadorNome: null, chave: null, cancelada: false,
}
afterEach(() => vi.restoreAllMocks())

describe('nota fiscal em XML ou PDF', () => {
  it('confere quem emitiu com os fornecedores', () => {
    const f = { documento: '90550101000129', nome: 'Limpeza Ltda' }
    expect(avisosDaNota(NOTA, [f])).toEqual([])
    expect(avisosDaNota(NOTA, [])).toEqual([])
    expect(avisosDaNota({ ...NOTA, emitenteDocumento: '90550101000200' }, [f])[0]).toContain('outra filial de Limpeza Ltda')
    expect(avisosDaNota({ ...NOTA, emitenteDocumento: '11222333000181', cancelada: true }, [f])).toEqual([
      expect.stringContaining('não é fornecedor daqui'), expect.stringContaining('cancelada'),
    ])
    expect(mesmoNumero('000.123', '123')).toBe(true)
    expect(mesmoNumero('0', '000')).toBe(true)
    expect(mesmoNumero('123-1', '1231')).toBe(false)
    expect(faltaNaNota(NOTA)).toBe('')
    expect(faltaNaNota({ ...NOTA, numero: null, valor: null })).toBe('número e valor')
  })

  it('lê o arquivo escolhido e entrega os dados ao formulário', async () => {
    let falha = false
    vi.spyOn(globalThis, 'fetch').mockImplementation(async () =>
      falha ? new Response('{"detail":"O arquivo tem mais de uma nota fiscal."}', { status: 422 }) : new Response(JSON.stringify(NOTA)),
    )
    const { emitted } = await renderizar(LerNota, { props: { fornecedores: [{ documento: '11222333000181', nome: 'Outra' }] } })
    const campo = screen.getByLabelText(/Arquivo da nota fiscal/)
    await fireEvent.change(campo, { target: { files: [new File(['<a/>'], 'n.xml')] } })
    expect(await screen.findByRole('status')).toHaveTextContent('NF-e 456, R$ 1.234,50')
    expect(screen.getByRole('alert')).toHaveTextContent('não é fornecedor daqui')
    expect(emitted().lida).toEqual([[NOTA]])
    falha = true
    await fireEvent.change(campo, { target: { files: [new File(['<a/>'], 'n.xml')] } })
    expect(await screen.findByText(/mais de uma nota/)).toBeInTheDocument()
    expect(emitted().lida).toHaveLength(1)
  })
})
