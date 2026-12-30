import userEvent from '@testing-library/user-event'
import { screen, waitFor } from '@testing-library/vue'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { hojeIso } from '../receita/formato'
import { renderizar, usuarioTeste } from '../../test/renderizar'
import AcessosPage from './AcessosPage.vue'
import DocumentosContratosPage from './DocumentosContratosPage.vue'
import EnviosRecebidosPage from './EnviosRecebidosPage.vue'
import type { EnvioRecebido } from './portalFornecedor'

const NOTA: EnvioRecebido = {
  envio: {
    id: 7, protocolo: '2026-000007', contratoId: 3, contrato: '12/2026', mesReferencia: '2026-11', documentoCodigo: null, documento: null,
    numeroNota: '55', dataEmissao: '2026-11-30', valorTotal: 1234.56, unidades: ['Unidade Santos'], situacao: 'ENVIADA',
    enviadoEm: '2026-12-01T12:00:00Z', analisadoEm: null, motivoDevolucao: null, arquivo: { id: 1, nome: 'nota.pdf', tamanho: 10 }, xml: null, divergencias: [],
  },
  fornecedor: 'Limpeza Ltda', documento: '90550101000129', enviadoPor: 'Rita (rita@limpeza.example)', analisadoPor: null,
}
const FGTS: EnvioRecebido = {
  ...NOTA,
  envio: {
    ...NOTA.envio, id: 8, documentoCodigo: 'FGTS', documento: 'FGTS (CRF)', numeroNota: null, dataEmissao: null, valorTotal: null,
    unidades: [], situacao: 'CONFERIDA', arquivo: { id: 2, nome: 'fgts.pdf', tamanho: 10 },
  },
}
const ACESSO = {
  id: 3, fornecedorId: 1, fornecedor: 'Limpeza Ltda', documento: '90550101000129', nome: 'Rita', email: 'rita@limpeza.example',
  situacao: 'CONVIDADO', conviteExpiraEm: '2027-01-04T12:00:00Z', ultimoAcessoEm: null,
}

const CONTRATO = {
  id: 3, numero: '12/2026', unidadeGestora: 'DPG', objeto: 'Limpeza', vigente: true, inicio: '2026-03', fim: '2099-02', fornecedores: ['Limpeza Ltda'],
  documentos: [{ id: 5, codigo: 'FGTS', nome: 'FGTS (CRF)', inicio: '2026-03', fim: null, incluidoPor: 'admin', incluidoEm: '2026-12-01T12:00:00Z' }],
}

function simular(perfil: string) {
  const envios: { url: string; corpo: unknown }[] = []
  vi.stubGlobal('fetch', async (url: string, o: RequestInit = {}) => {
    const resposta = (c: unknown) => new Response(JSON.stringify(c))
    if (o.method === 'POST') {
      envios.push({ url, corpo: JSON.parse(String(o.body)) })
      return resposta(url.includes('acessos') ? { acesso: ACESSO, convite: 'codigo-do-convite' } : NOTA)
    }
    if (url.endsWith('/usuario-atual')) return resposta(usuarioTeste(perfil))
    if (url.includes('/envios-fornecedores')) return resposta([NOTA, FGTS])
    if (url.endsWith('/documentos-contratos/tipos')) return resposta([{ codigo: 'FGTS', nome: 'FGTS (CRF)' }, { codigo: 'FOLHA', nome: 'Folha de ponto' }])
    if (url.endsWith('/documentos-contratos')) return resposta([CONTRATO])
    if (url.includes('/acessos-fornecedores')) return resposta([ACESSO])
    return resposta([])
  })
  return envios
}

describe('portal do fornecedor, lado da Defensoria', () => {
  afterEach(() => vi.unstubAllGlobals())

  it('mostra os documentos do mesmo contrato e mês, e devolver exige motivo', async () => {
    const envios = simular('ADMINISTRADOR')
    await renderizar(EnviosRecebidosPage)
    await userEvent.click(await screen.findByText('Nota fiscal 55'))
    expect(screen.getByRole('link', { name: /FGTS/ })).toHaveAttribute('href', '/api/v1/envios-fornecedores/arquivos/2')
    await userEvent.click(screen.getByRole('button', { name: 'Devolver' }))
    await userEvent.click(screen.getByRole('button', { name: 'Devolver ao fornecedor' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Informe o motivo')
    await userEvent.type(screen.getByLabelText(/Motivo da devolução/), 'Valor errado')
    await userEvent.click(screen.getByRole('button', { name: 'Devolver ao fornecedor' }))
    await waitFor(() => expect(envios).toEqual([{ url: '/api/v1/envios-fornecedores/7/devolucao', corpo: { motivo: 'Valor errado' } }]))
  })

  it('quem só consulta não confere nem devolve', async () => {
    simular('CONSULTA')
    await renderizar(EnviosRecebidosPage)
    await userEvent.click(await screen.findByText('Nota fiscal 55'))
    expect(await screen.findByRole('button', { name: 'Fechar' })).toBeVisible()
    expect(screen.queryByRole('button', { name: 'Devolver' })).toBeNull()
    expect(screen.queryByRole('button', { name: 'Marcar como conferido' })).toBeNull()
  })

  it('define os documentos do contrato: oferece só o que ele ainda não pede', async () => {
    const envios = simular('ADMINISTRADOR')
    await renderizar(DocumentosContratosPage)
    await userEvent.click(await screen.findByRole('button', { name: 'Definir documentos do contrato 12/2026' }))
    expect(screen.queryByRole('checkbox', { name: 'FGTS (CRF)' })).toBeNull()
    await userEvent.click(screen.getByRole('button', { name: 'Incluir no contrato' }))
    expect(await screen.findByText(/Marque ao menos um/)).toBeVisible()
    await userEvent.click(screen.getByRole('checkbox', { name: 'Folha de ponto' }))
    await userEvent.click(screen.getByRole('button', { name: 'Incluir no contrato' }))
    await waitFor(() => expect(envios).toEqual([
      { url: '/api/v1/documentos-contratos', corpo: { contratoId: 3, tipos: ['FOLHA'], inicio: hojeIso().slice(0, 7) } },
    ]))
  })

  it('quem só consulta vê os documentos do contrato, sem mudar', async () => {
    simular('CONSULTA')
    await renderizar(DocumentosContratosPage)
    await userEvent.click(await screen.findByRole('button', { name: 'Ver documentos do contrato 12/2026' }))
    expect(await screen.findByText(/desde Março\/2026/)).toBeVisible()
    expect(screen.queryByRole('button', { name: /Deixar de pedir/ })).toBeNull()
    expect(screen.queryByRole('button', { name: 'Incluir no contrato' })).toBeNull()
  })

  it('novo convite mostra o link uma vez', async () => {
    simular('ADMINISTRADOR')
    await renderizar(AcessosPage)
    await userEvent.click(await screen.findByRole('button', { name: 'Novo convite' }))
    expect(await screen.findByLabelText('Link do convite')).toHaveValue(`${window.location.origin}/portal/#/ativar/codigo-do-convite`)
  })
})
