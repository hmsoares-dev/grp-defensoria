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
  unidades: [{ codigo: 'U1', nome: 'Unidade Santos' }, { codigo: 'U2', nome: 'Unidade Sorocaba' }],
  regraDocumentos: 'TODAS', exigeTexto: true, tamanhoMaximoMb: 1, exigeXml: false, recusaDivergencia: false,
}
const CONTRATOS = [
  { id: 3, numero: '12/2026', unidadeGestora: 'DPG', objeto: 'Limpeza', vigente: true, meses: ['2026-12', '2026-11'] },
  { id: 4, numero: '40/2025', unidadeGestora: 'DPG', objeto: 'Vigilância', vigente: true, meses: ['2026-10'] },
]
const DOCUMENTOS = [
  { codigo: 'FGTS', nome: 'FGTS (CRF)', pedido: true }, { codigo: 'CNDT', nome: 'Trabalhista', pedido: true },
  { codigo: 'OUTRO', nome: 'Outro documento', pedido: false },
]
const ENVIO: Envio = {
  id: 7, protocolo: '2026-000007', contratoId: 3, contrato: '12/2026', mesReferencia: '2026-11', documentoCodigo: null, documento: null,
  numeroNota: '55', dataEmissao: '2026-11-30', valorTotal: 1234.56, unidades: ['Unidade Santos'], situacao: 'DEVOLVIDA',
  enviadoEm: '2026-12-01T12:00:00Z', analisadoEm: null, motivoDevolucao: 'Valor diferente do PDF.', arquivo: { id: 1, nome: 'nota.pdf', tamanho: 10 }, xml: null, divergencias: [],
}

const NOTA_VAZIA = { modelo: 'Nota', numero: null, emissao: null, valor: null, emitenteDocumento: null, emitenteNome: null, tomadorDocumento: null, tomadorNome: null, chave: null, cancelada: false }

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
    respostas = {
      'GET /sessao': () => json(SESSAO), 'GET /envios': () => json([ENVIO]),
      'GET /formulario': () => json(FORMULARIO), 'GET /contratos': () => json(CONTRATOS),
      'GET /contratos/3/documentos?mes=2026-11': () => json(DOCUMENTOS),
      'POST /notas/leitura': () => json(NOTA_VAZIA),
    }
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
    expect(rotas.currentRoute.value.name).toBe('envios')
    expect(screen.queryByRole('link', { name: 'Pagamentos' })).toBeNull()

    sessao.value = { ...SESSAO, pagamentosLiberados: true }
    expect(await screen.findByRole('link', { name: 'Pagamentos' })).toBeVisible()
  })

  const pdf = (nome: string, bytes = 8) => new File([new Uint8Array(bytes)], nome, { type: 'application/pdf' })
  const dadosDe = (corpo: FormData) =>
    new Promise<unknown>((ok) => {
      const leitor = new FileReader()
      leitor.onload = () => ok(JSON.parse(String(leitor.result)))
      leitor.readAsText(corpo.get('dados') as Blob)
    })

  it('abre as opções na ordem: contrato, mês e só então notas e demais documentos', async () => {
    await abrir('/enviar')
    const contrato = await screen.findByLabelText('Escolha o contrato')
    expect(screen.queryByLabelText('Escolha o mês e o ano')).toBeNull()
    expect(screen.queryByText('Notas fiscais')).toBeNull()

    await userEvent.click(contrato)
    await userEvent.click(await screen.findByRole('option', { name: /12\/2026/ }))
    const mes = await screen.findByLabelText('Escolha o mês e o ano')
    expect(screen.queryByText('Notas fiscais')).toBeNull()

    await userEvent.click(mes)
    expect(screen.queryByRole('option', { name: 'Outubro/2026' })).toBeNull()
    await userEvent.click(await screen.findByRole('option', { name: 'Novembro/2026' }))
    expect(await screen.findByText('Notas fiscais')).toBeVisible()
    expect(screen.getByText('Demais documentos')).toBeVisible()
    expect(screen.getByText('Nota fiscal 55')).toBeVisible()
    expect(await screen.findAllByText('Falta enviar')).toHaveLength(2)
  })

  it('trocar o contrato fecha o mês e os envios', async () => {
    const rotas = await abrir('/enviar?contrato=3&mes=2026-11')
    expect(await screen.findByText('Notas fiscais')).toBeVisible()
    await rotas.replace({ query: { contrato: 4, mes: '2026-11' } })
    await waitFor(() => expect(screen.queryByText('Notas fiscais')).toBeNull())
  })

  it('confere e envia a nota com o contrato e o mês escolhidos', async () => {
    respostas['POST /notas'] = () => json({ ...ENVIO, id: 8, numeroNota: '56', situacao: 'ENVIADA', motivoDevolucao: null }, 201)
    await abrir('/enviar?contrato=3&mes=2026-11')
    await userEvent.click(await screen.findByRole('button', { name: 'Incluir outra nota fiscal' }))
    await userEvent.click(screen.getByRole('button', { name: 'Enviar nota' }))
    for (const m of ['Informe o número da nota', 'Informe a data da emissão', 'Escolha ao menos uma Unidade', 'Anexe o arquivo em PDF']) {
      expect(await screen.findByText(m)).toBeInTheDocument()
    }
    await userEvent.type(screen.getByLabelText('Número da nota fiscal *'), '56')
    await userEvent.type(screen.getByLabelText('Data da emissão *'), hojeIso())
    await userEvent.type(screen.getByLabelText('Valor total *'), '1.234,56')
    await userEvent.click(screen.getByLabelText('Unidades do serviço *'))
    await userEvent.click(await screen.findByRole('option', { name: /Unidade Santos/ }))
    await userEvent.click(await screen.findByRole('option', { name: /Unidade Sorocaba/ }))
    await userEvent.upload(screen.getByLabelText(/PDF da nota fiscal/), pdf('nota.pdf', 1024 * 1024 + 1))
    await userEvent.click(screen.getByRole('button', { name: 'Enviar nota' }))
    expect(await screen.findByText('O arquivo passa de 1 MB')).toBeInTheDocument()
    expect(pedidos.some((p) => p.rota === 'POST /notas')).toBe(false)

    await userEvent.upload(screen.getByLabelText(/PDF da nota fiscal/), pdf('nota.pdf'))
    expect(await screen.findByText(/PDF aceito: a nota está em texto/)).toHaveTextContent('Digite os dados')
    await userEvent.click(screen.getByRole('button', { name: 'Enviar nota' }))
    expect(await screen.findByText('Nota fiscal 56')).toBeVisible()
    const corpo = pedidos.find((p) => p.rota === 'POST /notas')!.corpo as FormData
    expect(await dadosDe(corpo)).toEqual({
      contratoId: 3, mesReferencia: '2026-11', numeroNota: '56', dataEmissao: hojeIso(), unidades: ['U1', 'U2'], valorTotal: 1234.56,
    })
  })

  it('o XML da nota preenche os campos e mostra o que ficou diferente', async () => {
    respostas['GET /formulario'] = () => json({ ...FORMULARIO, exigeXml: true, recusaDivergencia: true })
    respostas['POST /notas/leitura'] = () =>
      json({ modelo: 'NFS-e nacional', numero: '77', emissao: '2026-11-30', valor: 1000.5, emitenteDocumento: '90550101000129', emitenteNome: 'Limpeza', tomadorDocumento: null, tomadorNome: null, chave: null, cancelada: false })
    respostas['POST /notas'] = () => json({ ...ENVIO, id: 8, numeroNota: '77' }, 201)
    await abrir('/enviar?contrato=3&mes=2026-11')
    await userEvent.click(await screen.findByRole('button', { name: 'Incluir outra nota fiscal' }))
    await userEvent.click(screen.getByRole('button', { name: 'Enviar nota' }))
    expect(await screen.findByText('Junte o XML da nota')).toBeInTheDocument()

    await userEvent.upload(screen.getByLabelText(/XML/), new File(['<NFSe/>'], 'nota.xml', { type: 'text/xml' }))
    expect(await screen.findByText(/Dados preenchidos pelo XML/)).toBeVisible()
    expect(screen.getByLabelText('Número da nota fiscal *')).toHaveValue('77')
    expect(screen.getByLabelText('Data da emissão *')).toHaveValue('2026-11-30')
    expect(screen.getByLabelText('Valor total *')).toHaveValue('1000,50')

    await userEvent.type(screen.getByLabelText('Valor total *'), '9')
    expect(await screen.findByText(/a nota não é aceita/)).toHaveTextContent('valor de R$ 1.000,50')
    await userEvent.type(screen.getByLabelText('Valor total *'), '{backspace}')
    await userEvent.click(screen.getByLabelText('Unidades do serviço *'))
    await userEvent.click(await screen.findByRole('option', { name: /Unidade Santos/ }))
    await userEvent.upload(screen.getByLabelText(/PDF da nota fiscal/), pdf('nota.pdf'))
    await screen.findByText(/PDF aceito/)
    await userEvent.click(screen.getByRole('button', { name: 'Enviar nota' }))
    expect(await screen.findByText('Nota fiscal 77')).toBeVisible()
    const corpo = pedidos.find((p) => p.rota === 'POST /notas')!.corpo as FormData
    expect((corpo.get('xml') as File).name).toBe('nota.xml')
  })

  it('recusa o PDF que é imagem e, aceito o certo, preenche só o que está vazio', async () => {
    respostas['POST /notas/leitura'] = () => json({ detail: 'Nota fiscal: o arquivo “foto.pdf” é uma imagem digitalizada.' }, 422)
    await abrir('/enviar?contrato=3&mes=2026-11')
    await userEvent.click(await screen.findByRole('button', { name: 'Incluir outra nota fiscal' }))
    await userEvent.type(screen.getByLabelText('Número da nota fiscal *'), '99')
    await userEvent.upload(screen.getByLabelText(/PDF da nota fiscal/), pdf('foto.pdf'))
    expect(await screen.findByText(/imagem digitalizada/)).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Enviar nota' }))
    expect(await screen.findByText(/imagem digitalizada/)).toBeInTheDocument()
    expect(pedidos.some((p) => p.rota === 'POST /notas')).toBe(false)

    respostas['POST /notas/leitura'] = () => json({ ...NOTA_VAZIA, numero: '78', valor: 50, emitenteDocumento: SESSAO.documento })
    await userEvent.upload(screen.getByLabelText(/PDF da nota fiscal/), pdf('nota.pdf'))
    expect(await screen.findByText(/PDF aceito/)).toHaveTextContent('Digite o que faltou: emissão.')
    expect(screen.getByLabelText('Valor total *')).toHaveValue('50,00')
    expect(screen.getByLabelText('Número da nota fiscal *')).toHaveValue('99')
    expect(screen.getByText(/O PDF tem/)).toHaveTextContent('número 78')
  })

  it('ao retirar o XML, volta aos dados do PDF e mantém o que foi digitado', async () => {
    const nota = (numero: string, emissao: string, valor: number) => () => json({ ...NOTA_VAZIA, numero, emissao, valor, emitenteDocumento: SESSAO.documento })
    respostas['POST /notas'] = () => json({ ...ENVIO, id: 8, numeroNota: '10' }, 201)
    respostas['POST /notas/leitura'] = nota('10', '2026-11-10', 100)
    await abrir('/enviar?contrato=3&mes=2026-11')
    await userEvent.click(await screen.findByRole('button', { name: 'Incluir outra nota fiscal' }))
    await userEvent.upload(screen.getByLabelText(/PDF da nota fiscal/), pdf('a.pdf'))
    await screen.findByText(/PDF aceito/)
    respostas['POST /notas/leitura'] = nota('20', '2026-11-20', 200)
    await userEvent.upload(screen.getByLabelText(/XML/), new File(['<a/>'], 'b.xml', { type: 'text/xml' }))
    await screen.findByText(/preenchidos pelo XML/)
    const valor = screen.getByLabelText('Valor total *')
    await userEvent.clear(valor)
    await userEvent.type(valor, '150,00')
    // o "x" que retira o arquivo não tem nome acessível no Quasar
    await userEvent.click(screen.getByLabelText(/XML/).closest('.q-field')!.querySelector('.q-field__focusable-action')!)
    await waitFor(() => expect(screen.getByLabelText('Número da nota fiscal *')).toHaveValue('10'))
    expect(screen.getByLabelText('Data da emissão *')).toHaveValue('2026-11-10')
    expect(valor).toHaveValue('150,00')
    expect(screen.getByText(/O PDF tem/)).toHaveTextContent('valor de R$ 100,00')

    await userEvent.click(screen.getByLabelText('Unidades do serviço *'))
    await userEvent.click(await screen.findByRole('option', { name: /Unidade Santos/ }))
    await userEvent.click(screen.getByRole('button', { name: 'Enviar nota' }))
    await waitFor(() => expect(pedidos.some((p) => p.rota === 'POST /notas')).toBe(true))
    const corpo = pedidos.find((p) => p.rota === 'POST /notas')!.corpo as FormData
    expect(await dadosDe(corpo)).toMatchObject({ numeroNota: '10', dataEmissao: '2026-11-10', valorTotal: 150 })
    expect(corpo.get('xml')).toBeNull()
  })

  it('clica no tipo de documento, junta o arquivo e atualiza o que falta', async () => {
    respostas['POST /documentos'] = () =>
      json({ ...ENVIO, id: 9, documentoCodigo: 'FGTS', documento: 'FGTS (CRF)', numeroNota: null, dataEmissao: null, valorTotal: null, unidades: [], situacao: 'ENVIADA', motivoDevolucao: null }, 201)
    await abrir('/enviar?contrato=3&mes=2026-11')
    await userEvent.click(await screen.findByRole('button', { name: /FGTS/ }))
    await userEvent.upload(screen.getByLabelText('PDF do documento'), pdf('grande.pdf', 1024 * 1024 + 1))
    expect(await screen.findByText('O arquivo passa de 1 MB')).toBeVisible()
    await userEvent.click(screen.getByRole('button', { name: /FGTS/ }))
    await userEvent.upload(screen.getByLabelText('PDF do documento'), pdf('fgts.pdf'))
    await userEvent.click(await screen.findByRole('button', { name: 'Enviar documento' }))
    await waitFor(() => expect(screen.getAllByText('Falta enviar')).toHaveLength(1))
    expect(screen.getByRole('button', { name: /FGTS.*Juntar outro/ })).toBeVisible()
    const corpo = pedidos.find((p) => p.rota === 'POST /documentos')!.corpo as FormData
    expect(await dadosDe(corpo)).toEqual({ contratoId: 3, mesReferencia: '2026-11', tipo: 'FGTS' })
  })

  it('convite vencido explica o que fazer', async () => {
    respostas['POST /convite'] = () => json({ detail: 'Este convite não vale mais.' }, 422)
    await abrir('/ativar/abc')
    expect(await screen.findByText(/não vale mais/)).toBeVisible()
  })

  it('sessão que termina no meio do uso volta para a entrada', async () => {
    const rotas = await abrir('/')
    respostas['GET /contratos'] = () => new Response(null, { status: 401 })
    await rotas.push('/enviar')
    await waitFor(() => expect(rotas.currentRoute.value.name).toBe('entrar'))
    expect(await screen.findByText(/Você saiu por segurança/)).toBeVisible()
  })
})
