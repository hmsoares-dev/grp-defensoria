import userEvent from '@testing-library/user-event'
import { render, screen, waitFor } from '@testing-library/vue'
import { Quasar } from 'quasar'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory } from 'vue-router'
import { opcoesQuasar } from '../quasar'
import { hojeIso } from '../features/receita/formato'
import PortalApp from './PortalApp.vue'
import { type Envio, sessao, sessaoTerminou } from './portal'
import { criarRotas } from './rotas'

const SESSAO = { nome: 'Rita Souza', email: 'rita@limpeza.example', fornecedor: 'Limpeza Ltda', documento: '90550101000129', pagamentosLiberados: false }
const FORMULARIO = {
  unidades: [{ codigo: 'U1', nome: 'Unidade Santos' }],
  certidoes: [{ codigo: 'FGTS', nome: 'FGTS (CRF)' }],
  regraCertidoes: 'AO_MENOS_UMA', exigeTexto: true, tamanhoMaximoMb: 1,
}
const ENVIO: Envio = {
  id: 7, protocolo: '2026-000007', numeroNota: '55', dataEmissao: '2026-11-30', valorTotal: 1234.56, mesReferencia: '2026-11-01',
  unidade: 'Unidade Santos', situacao: 'DEVOLVIDA', enviadoEm: '2026-12-01T12:00:00Z', analisadoEm: null,
  motivoDevolucao: 'Valor diferente do PDF.', arquivos: [{ id: 1, certidao: null, nome: 'nota.pdf', tamanho: 10 }],
}

let respostas: Record<string, () => Response>
const pedidos: { rota: string; corpo: unknown; cabecalhos: Record<string, string> }[] = []
const json = (corpo: unknown, status = 200) => new Response(JSON.stringify(corpo), { status })

async function abrir(rota: string) {
  const rotas = criarRotas(createMemoryHistory())
  await rotas.push(rota)
  render(PortalApp, { global: { plugins: [[Quasar, opcoesQuasar], rotas] } })
  await rotas.isReady()
  return rotas
}

describe('portal do fornecedor', () => {
  beforeEach(() => {
    sessao.value = undefined
    sessaoTerminou.value = false
    pedidos.length = 0
    respostas = { 'GET /sessao': () => json(SESSAO), 'GET /notas': () => json([ENVIO]), 'GET /formulario': () => json(FORMULARIO) }
    vi.stubGlobal('fetch', async (url: string, o: RequestInit) => {
      const rota = `${o.method} ${url.replace('/api/v1/portal', '')}`
      pedidos.push({ rota, corpo: o.body, cabecalhos: o.headers as Record<string, string> })
      return (respostas[rota] ?? (() => json({}, 404)))()
    })
  })
  afterEach(() => vi.unstubAllGlobals())

  it('sem sessão, só mostra a entrada; depois de entrar, as notas com o motivo da devolução', async () => {
    respostas['GET /sessao'] = () => new Response(null, { status: 401 })
    respostas['POST /sessao'] = () => json({ detail: 'E-mail ou senha incorretos.' }, 422)
    const rotas = await abrir('/')
    expect(rotas.currentRoute.value.name).toBe('entrar')
    await userEvent.type(screen.getByLabelText('E-mail'), 'rita@limpeza.example')
    await userEvent.type(screen.getByLabelText('Senha'), 'qualquer')
    await userEvent.click(screen.getByRole('button', { name: 'Entrar' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('E-mail ou senha incorretos.')

    respostas['POST /sessao'] = () => new Response(null, { status: 204 })
    respostas['GET /sessao'] = () => json(SESSAO)
    await userEvent.click(screen.getByRole('button', { name: 'Entrar' }))
    expect(await screen.findByText(/Valor diferente do PDF/)).toBeVisible()
    expect(pedidos.every((p) => p.cabecalhos['X-GRP-Portal'] === '1')).toBe(true)
  })

  it('pagamentos só aparecem quando liberados', async () => {
    const rotas = await abrir('/pagamentos')
    expect(rotas.currentRoute.value.name).toBe('notas')
    expect(screen.queryByRole('link', { name: 'Pagamentos' })).toBeNull()

    sessao.value = { ...SESSAO, pagamentosLiberados: true }
    expect(await screen.findByRole('link', { name: 'Pagamentos' })).toBeVisible()
  })

  it('confere os campos e os arquivos antes de enviar', async () => {
    await abrir('/nova')
    await userEvent.click(await screen.findByRole('button', { name: 'Enviar nota' }))
    for (const m of ['Informe o número da nota', 'Informe a data da emissão', 'Escolha a Unidade', 'Escolha o mês de referência', 'Anexe a nota fiscal', 'Anexe ao menos uma certidão.']) {
      expect(await screen.findByText(m)).toBeInTheDocument()
    }
    await userEvent.upload(screen.getByLabelText(/Nota fiscal \*/), new File([new Uint8Array(1024 * 1024 + 1)], 'nota.pdf', { type: 'application/pdf' }))
    await userEvent.click(screen.getByRole('button', { name: 'Enviar nota' }))
    expect(await screen.findByText('O arquivo passa de 1 MB')).toBeInTheDocument()
    expect(pedidos.some((p) => p.rota === 'POST /notas')).toBe(false)
  })

  it('envia os dados com a nota e as certidões e mostra o protocolo', async () => {
    respostas['POST /notas'] = () => json({ ...ENVIO, situacao: 'ENVIADA', motivoDevolucao: null }, 201)
    await abrir('/nova')
    const pdf = (nome: string) => new File(['%PDF-1.7'], nome, { type: 'application/pdf' })
    await userEvent.type(await screen.findByLabelText('Número da nota fiscal *'), '55')
    await userEvent.type(screen.getByLabelText('Data da emissão *'), hojeIso())
    await userEvent.type(screen.getByLabelText('Valor total *'), '1.234,56')
    await userEvent.click(screen.getByLabelText('Mês de referência *'))
    const [mes] = await screen.findAllByRole('option')
    await userEvent.click(mes)
    await userEvent.click(screen.getByLabelText('Unidade do serviço *'))
    await userEvent.click(await screen.findByRole('option', { name: 'Unidade Santos' }))
    await userEvent.upload(screen.getByLabelText(/Nota fiscal \*/), pdf('nota.pdf'))
    await userEvent.upload(screen.getByLabelText(/FGTS/), pdf('fgts.pdf'))
    await userEvent.click(screen.getByRole('button', { name: 'Enviar nota' }))
    expect(await screen.findByText('2026-000007')).toBeVisible()

    const corpo = pedidos.find((p) => p.rota === 'POST /notas')!.corpo as FormData
    expect(corpo.getAll('tiposCertidao')).toEqual(['FGTS'])
    expect((corpo.get('nota') as File).name).toBe('nota.pdf')
    const texto = await new Promise<string>((ok) => {
      const leitor = new FileReader()
      leitor.onload = () => ok(String(leitor.result))
      leitor.readAsText(corpo.get('dados') as Blob)
    })
    expect(JSON.parse(texto)).toMatchObject({ numeroNota: '55', valorTotal: 1234.56, unidade: 'U1', dataEmissao: hojeIso() })
  })

  it('convite vencido explica o que fazer', async () => {
    respostas['POST /convite'] = () => json({ detail: 'Este convite não vale mais.' }, 422)
    await abrir('/ativar/abc')
    expect(await screen.findByRole('alert')).toHaveTextContent('não vale mais')
  })

  it('sessão que termina no meio do uso volta para a entrada', async () => {
    const rotas = await abrir('/')
    respostas['GET /formulario'] = () => new Response(null, { status: 401 })
    await rotas.push('/nova')
    await waitFor(() => expect(rotas.currentRoute.value.name).toBe('entrar'))
    expect(await screen.findByText(/Você saiu por segurança/)).toBeVisible()
  })
})
