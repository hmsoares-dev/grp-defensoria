import { fireEvent, screen, waitFor } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar } from '../../test/renderizar'
import RegrasSistemaPage from './RegrasSistemaPage.vue'

const regra = (vigencias: unknown[]) => ({
  codigo: 'RECEITA_RESTITUICAO_ANO_ANTERIOR',
  modulo: 'Receita',
  nome: 'Restituição de receita de ano anterior',
  descricao: 'Em que ano conta.',
  opcoes: [
    { valor: 'ANO_DO_LANCAMENTO', nome: 'Ano da restituição', explicacao: 'O ano anterior não muda.' },
    { valor: 'NAO_DIMINUI', nome: 'Nenhum ano', explicacao: 'Só fica registrada.' },
  ],
  vigencias,
})
const inicial = { id: 1, valor: 'ANO_DO_LANCAMENTO', inicio: '2000-01-01', fim: null, motivo: 'Inicial', registradoPor: 'migracao', registradoEm: '2026-12-25T10:00:00Z' }

function simular(podeAlterar: boolean, vigencias: unknown[]) {
  return vi.spyOn(globalThis, 'fetch').mockImplementation(async (_url, init) => {
    if (init?.method === 'DELETE') return new Response(null, { status: 204 })
    if (init?.method === 'POST') return new Response(JSON.stringify(inicial), { status: 201 })
    return new Response(JSON.stringify({ podeAlterar, regras: [regra(vigencias)] }))
  })
}

describe('RegrasSistemaPage', () => {
  afterEach(() => vi.restoreAllMocks())

  it('mostra a regra em vigor e deixa o administrador mudar, com data e motivo', async () => {
    const fetch = simular(true, [inicial])
    await renderizar(RegrasSistemaPage)
    expect((await screen.findAllByText('Ano da restituição')).length).toBeGreaterThan(0)
    expect(screen.getByText(/desde 01\/01\/2000/)).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('button', { name: /Mudar regra/ }))
    await fireEvent.click(await screen.findByRole('radio', { name: 'Nenhum ano' }))
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))
    expect(await screen.findByText('Informe a data de início e o motivo.')).toBeInTheDocument()
    await fireEvent.update(screen.getByLabelText(/Vale a partir de/), '2099-01-01')
    await fireEvent.update(screen.getByLabelText(/Motivo \*/), 'Orientação da Contadoria')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))
    await waitFor(() => {
      const envio = fetch.mock.calls.find(([, init]) => init?.method === 'POST')
      expect(String(envio?.[0])).toBe('/api/v1/regras-sistema/RECEITA_RESTITUICAO_ANO_ANTERIOR/vigencias')
      expect(JSON.parse(String(envio?.[1]?.body))).toEqual({ valor: 'NAO_DIMINUI', inicio: '2099-01-01', motivo: 'Orientação da Contadoria' })
    })
  })

  it('mostra a mudança marcada, que pode ser cancelada, sem trocar a regra em vigor', async () => {
    const marcada = { ...inicial, id: 2, valor: 'NAO_DIMINUI', inicio: '2099-01-01' }
    const fetch = simular(true, [marcada, { ...inicial, fim: '2098-12-31' }])
    await renderizar(RegrasSistemaPage)
    expect(await screen.findByText(/A partir de 01\/01\/2099/)).toBeInTheDocument()
    expect(screen.getByText(/desde 01\/01\/2000/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Mudar regra/ })).not.toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: 'Cancelar mudança' }))
    await waitFor(() => expect(fetch.mock.calls.some(([, init]) => init?.method === 'DELETE')).toBe(true))
  })

  it('quem não é administrador só consulta', async () => {
    simular(false, [inicial])
    await renderizar(RegrasSistemaPage)
    expect(await screen.findByText(/Só o Administrador e o Administrador Geral podem mudar/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Mudar regra/ })).not.toBeInTheDocument()
  })

  it('regra de número: mostra com a unidade e só aceita dentro da faixa', async () => {
    const limite = {
      ...regra([{ ...inicial, valor: '65492.11' }]), codigo: 'LICITACAO_DISPENSA_COMPRAS', modulo: 'Licitações', opcoes: [],
      numero: { minimo: 1, maximo: 1000000, casas: 2, unidade: 'REAIS', textoUnidade: 'R$' },
    }
    const fetch = vi.spyOn(globalThis, 'fetch').mockImplementation(async (_url, init) =>
      init?.method === 'POST' ? new Response(JSON.stringify(inicial), { status: 201 }) : new Response(JSON.stringify({ podeAlterar: true, regras: [limite] })))
    await renderizar(RegrasSistemaPage)
    expect((await screen.findAllByText(/R\$\s65\.492,11/)).length).toBeGreaterThan(0)
    await fireEvent.click(screen.getByRole('button', { name: /Mudar regra/ }))
    const campo = await screen.findByLabelText(/Novo valor/)
    expect(campo).toHaveValue('65.492,11')
    await fireEvent.update(screen.getByLabelText(/Motivo \*/), 'Decreto de 2027')
    await fireEvent.update(campo, '2.000.000,00')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))
    expect(await screen.findByText(/Informe um número de R\$/)).toBeInTheDocument()
    await fireEvent.update(campo, '68.000,50')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))
    await waitFor(() => {
      const envio = fetch.mock.calls.find(([, init]) => init?.method === 'POST')
      expect(JSON.parse(String(envio?.[1]?.body))).toMatchObject({ valor: '68000.5', motivo: 'Decreto de 2027' })
    })
  })

  it('regra de cor: mostra o contraste com as outras cores e grava o código', async () => {
    const cor = (codigo: string, chave: string, valor: string, par: string) => ({
      ...regra([{ ...inicial, valor }]), codigo, nome: codigo, modulo: 'Aparência', opcoes: [], cor: { tema: 'ESCURO', chave, pares: [{ regra: par, minimo: 4.5 }] },
    })
    const regras = [cor('TEXTO', 'texto', '#E6EDE9', 'FUNDO'), cor('FUNDO', 'fundo', '#121A17', 'TEXTO')]
    const fetch = vi.spyOn(globalThis, 'fetch').mockImplementation(async (_url, init) =>
      init?.method === 'POST' ? new Response(JSON.stringify(inicial), { status: 201 }) : new Response(JSON.stringify({ podeAlterar: true, regras })))
    await renderizar(RegrasSistemaPage)
    await fireEvent.click(await screen.findByRole('button', { name: 'Mudar regra: TEXTO' }))
    const campo = await screen.findByLabelText('Nova cor *')
    await fireEvent.update(campo, '#333333')
    expect(await screen.findByText(/Difícil de ler/)).toBeInTheDocument()
    await fireEvent.update(campo, '#ffffff')
    await waitFor(() => expect(screen.queryByText(/Difícil de ler/)).not.toBeInTheDocument())
    await fireEvent.update(screen.getByLabelText(/Motivo \*/), 'Comunicação')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))
    await waitFor(() => {
      const envio = fetch.mock.calls.find(([, init]) => init?.method === 'POST')
      expect(JSON.parse(String(envio?.[1]?.body)).valor).toBe('#FFFFFF')
    })
  })

  it('no texto de um documento, põe o dado na posição do cursor e manda o texto inteiro', async () => {
    const termo = {
      codigo: 'EQUIPAMENTO_TERMO_RECEBIMENTO', modulo: 'Licenças e equipamentos', nome: 'Modelo do termo', descricao: '', opcoes: [],
      modelo: { maximo: 8000, marcadores: [{ nome: 'cargo', explicacao: 'Cargo da pessoa' }] },
      vigencias: [{ ...inicial, valor: 'TERMO\nEu, {responsavel}.' }],
    }
    const fetch = vi.spyOn(globalThis, 'fetch').mockImplementation(async (_url, init) =>
      init?.method === 'POST' ? new Response(JSON.stringify(inicial), { status: 201 }) : new Response(JSON.stringify({ podeAlterar: true, regras: [termo] })))
    await renderizar(RegrasSistemaPage)
    expect((await screen.findAllByText('Ver o texto')).length).toBeGreaterThan(0)
    await fireEvent.click(screen.getByRole('button', { name: /Mudar regra/ }))
    const campo = (await screen.findByLabelText('Novo texto *')) as HTMLTextAreaElement
    campo.setSelectionRange(5, 5)
    await fireEvent.click(screen.getByRole('button', { name: 'Pôr no texto: Cargo da pessoa' }))
    await fireEvent.update(screen.getByLabelText(/Motivo \*/), 'Orientação')
    await fireEvent.click(screen.getByRole('button', { name: 'Salvar' }))
    await waitFor(() => {
      const envio = fetch.mock.calls.find(([, init]) => init?.method === 'POST')
      expect(JSON.parse(String(envio?.[1]?.body)).valor).toBe('TERMO{cargo}\nEu, {responsavel}.')
    })
  })
})
