import { fireEvent, screen, waitFor } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { renderizar, usuarioTeste } from '../../test/renderizar'
import DialogoFornecedor from '../contratos/DialogoFornecedor.vue'
import FormularioUnidade from '../unidades/FormularioUnidade.vue'

const regra = (codigo: string, valor: string) => ({
  codigo, modulo: 'Preenchimento automático', nome: codigo, descricao: '', opcoes: [],
  vigencias: [{ id: 1, valor, inicio: '2000-01-01', fim: null, motivo: '', registradoPor: '', registradoEm: '' }],
})
const EMPRESA = {
  cnpj: '90550101000129', razaoSocial: 'LIMPEZA LTDA', nomeFantasia: null, situacao: 'ATIVA', situacaoDesde: '2020-01-01', ativa: true,
  email: 'contato@limpeza.example', telefone: '1130000000',
  endereco: { cep: '01310100', logradouro: 'AVENIDA PAULISTA', numero: '1000', complemento: null, bairro: 'BELA VISTA', municipio: 'SAO PAULO', uf: 'SP' },
}

function api(empresa: unknown, cep: Record<string, unknown> = {}, valor = 'PERMITE') {
  const consultas: string[] = []
  vi.spyOn(globalThis, 'fetch').mockImplementation(async (url) => {
    const u = String(url)
    if (u.includes('/consultas/')) {
      const numero = u.split('/').pop()!
      consultas.push(numero)
      const corpo = u.includes('/cnpj/') ? empresa : cep[numero]
      return corpo ? new Response(JSON.stringify(corpo)) : new Response(JSON.stringify({ detail: 'Não encontrado. Preencha à mão.' }), { status: 404 })
    }
    if (u.endsWith('/regras-sistema')) return new Response(JSON.stringify({ podeAlterar: false, regras: [regra('CONSULTA_CNPJ', valor), regra('CONSULTA_CEP', valor)] }))
    if (u.endsWith('/usuario-atual')) return new Response(JSON.stringify(usuarioTeste('ADMINISTRADOR')))
    return new Response(u.endsWith('/listas-sistema') ? '{"podeAlterar":false,"listas":[]}' : '[]')
  })
  return consultas
}

/** O diálogo só monta o conteúdo depois de aberto. */
async function abrirFornecedor() {
  const r = await renderizar(DialogoFornecedor, { props: { modelValue: false } })
  await r.rerender({ modelValue: true })
  await screen.findByLabelText('CNPJ *')
  return r
}

describe('preenchimento pelo CNPJ', () => {
  afterEach(() => vi.restoreAllMocks())

  it('preenche o que está vazio e não troca o que a pessoa digitou', async () => {
    const consultas = api(EMPRESA)
    await abrirFornecedor()
    await screen.findByRole('button', { name: 'Consultar o CNPJ na Receita Federal' })
    await fireEvent.update(screen.getByLabelText('Telefone'), '(11) 5555-0000')
    await fireEvent.update(screen.getByLabelText('CNPJ *'), '90.550.101/0001-29')
    expect(await screen.findByText(/situação ativa na Receita Federal/)).toBeInTheDocument()
    expect(screen.getByLabelText('Razão social *')).toHaveValue('LIMPEZA LTDA')
    expect(screen.getByLabelText('Telefone')).toHaveValue('(11) 5555-0000')
    expect(screen.getByLabelText('CEP')).toHaveValue('01310-100')
    expect(screen.getByLabelText('Município')).toHaveValue('SAO PAULO')
    // o CEP que veio da Receita não é consultado outra vez
    expect(consultas).toEqual(['90550101000129'])
  })

  it('avisa quando a empresa está baixada', async () => {
    api({ ...EMPRESA, situacao: 'BAIXADA', situacaoDesde: '2024-05-10', ativa: false })
    await abrirFornecedor()
    await screen.findByRole('button', { name: 'Consultar o CNPJ na Receita Federal' })
    await fireEvent.update(screen.getByLabelText('CNPJ *'), '90.550.101/0001-29')
    expect(await screen.findByRole('alert')).toHaveTextContent('LIMPEZA LTDA está baixada desde 10/05/2024')
  })

  it('CNPJ inválido ou consulta desligada em Tabelas: nada sai do GRP', async () => {
    const consultas = api(EMPRESA, {}, 'NAO_PERMITE')
    await abrirFornecedor()
    await fireEvent.update(screen.getByLabelText('CNPJ *'), '90.550.101/0001-29')
    await fireEvent.update(screen.getByLabelText('CEP'), '01310-100')
    await new Promise((ok) => setTimeout(ok, 50))
    expect(consultas).toEqual([])
    expect(screen.queryByRole('button', { name: 'Consultar o CNPJ na Receita Federal' })).toBeNull()
  })
})

describe('preenchimento pelo CEP', () => {
  afterEach(() => vi.restoreAllMocks())

  it('preenche o endereço, e o novo CEP troca o anterior', async () => {
    const consultas = api(null, {
      '01310100': { cep: '01310100', logradouro: 'Avenida Paulista', numero: null, complemento: null, bairro: 'Bela Vista', municipio: 'São Paulo', uf: 'SP' },
      '11013000': { cep: '11013000', logradouro: 'Rua do Porto', numero: null, complemento: null, bairro: 'Centro', municipio: 'Santos', uf: 'SP' },
    })
    await renderizar(FormularioUnidade)
    await waitFor(() => expect(vi.mocked(globalThis.fetch).mock.calls.some(([u]) => String(u).endsWith('/regras-sistema'))).toBe(true))
    await new Promise((ok) => setTimeout(ok, 20))
    await fireEvent.update(screen.getByLabelText('CEP'), '01310-100')
    expect(await screen.findByText(/Falta o número/)).toBeInTheDocument()
    expect(screen.getByLabelText(/Logradouro/)).toHaveValue('Avenida Paulista')
    await fireEvent.update(screen.getByLabelText('Número'), '10')
    await fireEvent.update(screen.getByLabelText('CEP'), '11013-000')
    expect(await screen.findByText(/Endereço trocado/)).toBeInTheDocument()
    expect(screen.getByLabelText('Município')).toHaveValue('Santos')
    expect(screen.getByLabelText('Número')).toHaveValue('10')

    await fireEvent.update(screen.getByLabelText('CEP'), '99999-999')
    expect(await screen.findByText(/Preencha à mão/)).toBeInTheDocument()
    expect(consultas).toEqual(['01310100', '11013000', '99999999'])
  })
})
